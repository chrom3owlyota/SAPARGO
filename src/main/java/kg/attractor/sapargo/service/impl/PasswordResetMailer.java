package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.Language;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class PasswordResetMailer {
    private static final String RU_SUBJECT = "SaparGo: восстановление пароля";
    private static final String KY_SUBJECT = "SaparGo: сырсөздү калыбына келтирүү";
    private static final String EN_SUBJECT = "SaparGo: password recovery";

    private static final String RU_TEXT = """
            Здравствуйте, %s!

            Мы получили запрос на восстановление пароля для вашего аккаунта SaparGo. Чтобы задать новый пароль, перейдите по ссылке:

            %s

            Ссылка действует %d минут и может быть использована один раз.

            Если вы не запрашивали восстановление, просто проигнорируйте это письмо — ваш пароль останется прежним.
            """;

    private static final String KY_TEXT = """
            Саламатсызбы, %s!

            SaparGo аккаунтуңуздун сырсөзүн калыбына келтирүү өтүнүчүн алдык. Жаңы сырсөз коюу үчүн шилтемеге өтүңүз:

            %s

            Шилтеме %d мүнөт жарактуу жана бир гана жолу колдонулат.

            Эгер сиз калыбына келтирүүнү сураган эмес болсоңуз, бул катты көңүлгө албаңыз — сырсөзүңүз өзгөрбөйт.
            """;

    private static final String EN_TEXT = """
            Hello, %s!

            We received a request to reset the password for your SaparGo account. To set a new password, follow the link:

            %s

            The link is valid for %d minutes and can be used only once.

            If you did not request a password reset, just ignore this email — your password will stay the same.
            """;

    private final JavaMailSender mailSender;
    private final String from;
    private final String appUrl;

    public PasswordResetMailer(JavaMailSender mailSender,
                               @Value("${sapargo.mail.from:}") String from,
                               @Value("${spring.mail.username:}") String username,
                               @Value("${sapargo.app-url:http://localhost:8080}") String appUrl) {
        this.mailSender = mailSender;
        this.from = from == null || from.isBlank() ? username : from;
        this.appUrl = appUrl;
    }

    public void send(User user, String token, Duration lifetime) {
        Language language = user.getLanguage() == null ? Language.RU : user.getLanguage();
        SimpleMailMessage message = new SimpleMailMessage();
        if (from != null && !from.isBlank()) {
            message.setFrom(from);
        }
        message.setTo(user.getEmail());
        String text = switch (language) {
            case KY -> KY_TEXT;
            case EN -> EN_TEXT;
            case RU -> RU_TEXT;
        };
        message.setSubject(switch (language) {
            case KY -> KY_SUBJECT;
            case EN -> EN_SUBJECT;
            case RU -> RU_SUBJECT;
        });
        message.setText(text.formatted(user.getName(), link(token), lifetime.toMinutes()));
        mailSender.send(message);
    }

    private String link(String token) {
        String base = appUrl.endsWith("/") ? appUrl.substring(0, appUrl.length() - 1) : appUrl;
        return base + "/reset-password.html#token=" + token;
    }
}