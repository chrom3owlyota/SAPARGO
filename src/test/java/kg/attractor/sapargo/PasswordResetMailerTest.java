package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.service.impl.PasswordResetMailer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PasswordResetMailerTest {
    @ParameterizedTest
    @EnumSource(Language.class)
    void sendsOnlyToBoundEmailWithLocalizedSubjectAndTokenInFragment(Language language) {
        JavaMailSender sender = mock(JavaMailSender.class);
        PasswordResetMailer mailer = new PasswordResetMailer(sender, "support@example.com", "", "https://sapargo.test/");
        User user = new User();
        user.setName("User");
        user.setEmail("bound@example.com");
        user.setLanguage(language);
        mailer.send(user, "test-token", Duration.ofMinutes(30));
        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertArrayEquals(new String[]{"bound@example.com"}, message.getValue().getTo());
        assertNull(message.getValue().getCc());
        assertNull(message.getValue().getBcc());
        assertEquals(switch (language) {
            case KY -> "SaparGo: сырсөздү калыбына келтирүү";
            case EN -> "SaparGo: password recovery";
            case RU -> "SaparGo: восстановление пароля";
        }, message.getValue().getSubject());
        assertTrue(message.getValue().getText().contains("https://sapargo.test/reset-password.html#token=test-token"));
    }
}
