package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import lombok.extern.slf4j.Slf4j;

/**
 * Fallback {@link BenachrichtigungSender}: logs Empfänger and subject of the Benachrichtigung,
 * without real SMTP. Takes effect as long as no SMTP is configured (no {@code spring.mail.host});
 * with configuration the {@link JavaMailBenachrichtigungSender} takes over — see {@link
 * BenachrichtigungConfig}.
 */
@Slf4j
class LoggingBenachrichtigungSender implements BenachrichtigungSender {

  @Override
  public void send(Message message) {
    log.info(
        "Benachrichtigung (no SMTP configured) to {} — \"{}\"",
        message.empfaenger(),
        message.subject());
  }
}
