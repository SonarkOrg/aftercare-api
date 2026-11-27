package com.aftercare.aftercareapi.Services.notifications;

import com.aftercare.aftercareapi.Enums.NotificationChannel;
import com.aftercare.aftercareapi.config.NotificationProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.mail.MailSenderAutoConfiguration;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PRIV-A-46. The test resources shadow {@code src/main/resources/application.yml}, so the real defaults are loaded from
 * the main file explicitly and bound by Spring Boot's mail auto-configuration.
 */
class SmtpTlsTests {

    private static final Path MAIN_YML = locateMainYml();

    private static Path locateMainYml() {
        Path p = Path.of("src/main/resources/application.yml");
        if (!Files.exists(p)) {
            throw new IllegalStateException("run from the module root: " + p.toAbsolutePath());
        }
        return p;
    }

    private ApplicationContextRunner mailRunner(String... overrides) {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class))
                .withInitializer(ctx -> {
                    try {
                        Resource yml = new FileSystemResource(MAIN_YML);
                        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load("main-application-yml", yml);
                        sources.forEach(s -> ctx.getEnvironment().getPropertySources().addLast(s));
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                })
                .withPropertyValues(overrides);
    }

    @Test
    void theDefaultPropertiesRequireStarttlsAndCheckTheServerIdentity() {
        mailRunner("spring.mail.host=smtp.example.invalid").run(ctx -> {
            JavaMailSenderImpl sender = (JavaMailSenderImpl) ctx.getBean(JavaMailSender.class);
            var props = sender.getJavaMailProperties();
            assertEquals("true", props.getProperty("mail.smtp.starttls.enable"));
            assertEquals("true", props.getProperty("mail.smtp.starttls.required"));
            assertEquals("true", props.getProperty("mail.smtp.ssl.checkserveridentity"));
            assertEquals("false", props.getProperty("mail.smtp.ssl.enable"));
            assertEquals("TLSv1.2 TLSv1.3", props.getProperty("mail.smtp.ssl.protocols"));
        });
    }

    @Test
    void smtpStarttlsFalseTurnsOffBothFlagsAndImplicitTlsCanBeSet() {
        mailRunner("spring.mail.host=smtp.example.invalid", "SMTP_STARTTLS=false", "SMTP_IMPLICIT_TLS=true").run(ctx -> {
            var props = ((JavaMailSenderImpl) ctx.getBean(JavaMailSender.class)).getJavaMailProperties();
            assertEquals("false", props.getProperty("mail.smtp.starttls.enable"));
            assertEquals("false", props.getProperty("mail.smtp.starttls.required"));
            assertEquals("true", props.getProperty("mail.smtp.ssl.enable"));
        });
    }

    /** A server that never offers STARTTLS: the client must give up before AUTH or MAIL FROM. */
    @Test
    void aServerWithoutStarttlsGetsNeitherCredentialsNorMail() throws Exception {
        List<String> transcript = new CopyOnWriteArrayList<>();
        try (ServerSocket server = new ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
            Thread t = new Thread(() -> serve(server, transcript));
            t.setDaemon(true);
            t.start();
            mailRunner("spring.mail.host=127.0.0.1", "spring.mail.port=" + server.getLocalPort(),
                    "spring.mail.username=zz-user", "spring.mail.password=zz-secret").run(ctx -> {
                JavaMailSender mail = ctx.getBean(JavaMailSender.class);
                NotificationProperties props = new NotificationProperties(
                        new NotificationProperties.Email("smtp", "Clinique Test <no-reply@clinique.example>"),
                        new NotificationProperties.Sms("log", new NotificationProperties.Twilio("", "", "", "https://api.twilio.com")),
                        Duration.ofSeconds(30), 50, 300, 4, 3, new NotificationProperties.QuietHours("21:00", "08:00"));
                SendResult r = new SmtpEmailSender(mail, props).send(new OutboundMessage(NotificationChannel.EMAIL,
                        "patient@example.com", "Sujet", "Corps", 1L, "CHECKIN_REMINDER", "p•••@example.com"));
                assertInstanceOf(SendResult.Transient.class, r, String.valueOf(r));
            });
            t.join(3000);
        }
        assertFalse(transcript.isEmpty(), "the client never connected");
        String all = String.join("\n", transcript).toUpperCase();
        assertTrue(all.contains("EHLO"), all);
        assertFalse(all.contains("AUTH"), all);
        assertFalse(all.contains("MAIL FROM"), all);
        assertFalse(all.contains("ZZ-SECRET"), all);
    }

    private static void serve(ServerSocket server, List<String> transcript) {
        try (Socket s = server.accept();
             BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
             OutputStream out = s.getOutputStream()) {
            s.setSoTimeout(5000);
            out.write("220 fake.invalid ESMTP\r\n".getBytes(StandardCharsets.US_ASCII));
            out.flush();
            String line;
            while ((line = in.readLine()) != null) {
                transcript.add(line);
                String u = line.toUpperCase();
                if (u.startsWith("EHLO") || u.startsWith("HELO")) {
                    out.write("250 fake.invalid\r\n".getBytes(StandardCharsets.US_ASCII)); // no 250-STARTTLS
                } else if (u.startsWith("QUIT")) {
                    out.write("221 bye\r\n".getBytes(StandardCharsets.US_ASCII));
                    out.flush();
                    return;
                } else {
                    out.write("250 ok\r\n".getBytes(StandardCharsets.US_ASCII));
                }
                out.flush();
            }
        } catch (IOException e) {
            // the client hung up: expected
        }
    }
}
