package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import com.vaadin.flow.i18n.DefaultI18NProvider;
import com.vaadin.flow.i18n.I18NProvider;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Chooses the active {@link BenachrichtigungSender} implementation: if SMTP is configured ({@code
 * spring.mail.host} set), the {@link JavaMailBenachrichtigungSender} sends real mails. Without SMTP
 * the {@link FileBenachrichtigungSender} puts them down as files, provided {@code
 * elternsprechtag.mail.ablage} is set (documentation run); otherwise the {@link
 * LoggingBenachrichtigungSender logging stand-in} takes over (development/test).
 */
@Configuration
class BenachrichtigungConfig {

  @Bean
  @ConditionalOnProperty(prefix = "spring.mail", name = "host")
  BenachrichtigungSender javaMailBenachrichtigungSender(
      JavaMailSender mailSender, @Value("${elternsprechtag.mail.absender}") String senderAddress) {
    return new JavaMailBenachrichtigungSender(mailSender, senderAddress);
  }

  /**
   * Without SMTP, but with the mail directory set: every message as a file. That is needed by the
   * documentation run, which picks up the mail texts for the user documentation. Stands after the
   * JavaMail sender, so that a configured mail server always wins.
   */
  @Bean
  @ConditionalOnProperty(prefix = "elternsprechtag.mail", name = "ablage")
  @ConditionalOnMissingBean(BenachrichtigungSender.class)
  BenachrichtigungSender fileBenachrichtigungSender(
      @Value("${elternsprechtag.mail.ablage}") Path directory) {
    return new FileBenachrichtigungSender(directory);
  }

  @Bean
  @ConditionalOnMissingBean(BenachrichtigungSender.class)
  BenachrichtigungSender loggingBenachrichtigungSender() {
    return new LoggingBenachrichtigungSender();
  }

  /**
   * Provides an injectable {@link I18NProvider} for the mail text. The dispatch runs in an {@code
   * @Async} background thread without a Vaadin {@code UI} context, so that the usual {@code
   * Component#getTranslation(...)} does not work there — the wording service therefore uses the
   * provider directly, which reads from {@code vaadin-i18n/translations.properties}. {@link
   * ConditionalOnMissingBean} leaves a provider that already exists (e.g. one registered by Vaadin)
   * untouched.
   */
  @Bean
  @ConditionalOnMissingBean(I18NProvider.class)
  I18NProvider i18NProvider() {
    return new DefaultI18NProvider(List.of(Locale.GERMANY));
  }
}
