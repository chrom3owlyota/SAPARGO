package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.PasswordResetConfirmRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.PasswordResetToken;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.repository.PasswordResetTokenRepository;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.PasswordResetService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class PasswordResetServiceImpl implements PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetServiceImpl.class);
    private static final Duration TOKEN_LIFETIME = Duration.ofMinutes(30);
    private static final int TOKEN_BYTES = 32;

    private final UserService users;
    private final PasswordResetTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetRateLimiter rateLimiter;
    private final PasswordResetMailer mailer;
    private final TransactionTemplate transactionTemplate;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetServiceImpl(
            UserService users,
            PasswordResetTokenRepository tokens,
            PasswordEncoder passwordEncoder,
            PasswordResetRateLimiter rateLimiter,
            PasswordResetMailer mailer,
            TransactionTemplate transactionTemplate) {
        this.users = users;
        this.tokens = tokens;
        this.passwordEncoder = passwordEncoder;
        this.rateLimiter = rateLimiter;
        this.mailer = mailer;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void requestReset(String email) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (!rateLimiter.tryAcquire(normalized)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_requests");
        }

        Optional<User> found = users.findOptionalByEmail(normalized);
        if (found.isEmpty()) {
            return;
        }

        User user = found.get();
        String token = newToken();
        UUID tokenId = transactionTemplate.execute(status -> {
            PasswordResetToken entity = new PasswordResetToken();
            entity.setUser(user);
            entity.setTokenHash(hash(token));
            entity.setExpiresAt(OffsetDateTime.now().plus(TOKEN_LIFETIME));
            return tokens.save(entity).getId();
        });

        try {
            mailer.send(user, token, TOKEN_LIFETIME);
        } catch (RuntimeException exception) {
            log.warn("Password reset email was not sent for user {}: {}", user.getId(),
                    exception.getClass().getSimpleName());
            transactionTemplate.executeWithoutResult(status -> tokens.findById(tokenId)
                    .ifPresent(entity -> entity.setUsedAt(OffsetDateTime.now())));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void checkToken(String token) {
        ensureUsable(tokens.findByTokenHash(hash(token)));
    }

    @Override
    @Transactional
    public void resetPassword(PasswordResetConfirmRequest request) {
        validatePassword(request);

        String tokenHash = hash(request.token());
        UUID userId = tokens.findUserIdByTokenHash(tokenHash)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "reset_link_invalid"));
        User user = users.findByIdForUpdate(userId);
        PasswordResetToken token = ensureUsable(tokens.findForUpdate(tokenHash));
        OffsetDateTime now = OffsetDateTime.now();
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setSessionVersion(user.getSessionVersion() + 1);
        users.save(user);
        token.setUsedAt(now);
        tokens.invalidateActive(user.getId(), now);
    }

    private PasswordResetToken ensureUsable(Optional<PasswordResetToken> found) {
        PasswordResetToken token = found.orElseThrow(() ->
                new ApiException(HttpStatus.BAD_REQUEST, "reset_link_invalid"));
        if (token.getUsedAt() != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "reset_link_used");
        }
        if (!token.getExpiresAt().isAfter(OffsetDateTime.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "reset_link_expired");
        }
        return token;
    }

    private void validatePassword(PasswordResetConfirmRequest request) {
        if (!request.password().equals(request.passwordConfirmation())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "password_mismatch",
                    Map.of("passwordConfirmation", "password_mismatch"));
        }
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    Map.of("password", "invalid_length"));
        }
    }

    private String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
