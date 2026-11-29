package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * {@link BenachrichtigungSender} with real SMTP dispatch through a {@link JavaMailSender}. Pure
 * transport: builds a {@link SimpleMailMessage} from the finished {@link Message} (sender from
 * {@code elternsprechtag.mail.absender}, plain text, no attachment) and sends it — subject and text
 * are worded by the respective service. The active implementation in production as soon as SMTP is
 * configured ({@code spring.mail.host}); without configuration the {@link
 * LoggingBenachrichtigungSender logging stand-in} takes over — see {@link BenachrichtigungConfig}.
 *
 * <p>A delivery error throws a {@link org.springframework.mail.MailException} (RuntimeException);
 * the calling core logic catches it per message and carries on sending best-effort.
 */
@Slf4j
class JavaMailBenachrichtigungSender implements BenachrichtigungSender {

  private final JavaMailSender mailSender;
  private final String senderAddress;

  JavaMailBenachrichtigungSender(JavaMailSender mailSender, String senderAddress) {
    this.mailSender = mailSender;
    this.senderAddress = senderAddress;
  }

  @Override
  public void send(Message message) {
    SimpleMailMessage mail = new SimpleMailMessage();
    mail.setFrom(senderAddress);
    mail.setTo(message.empfaenger());
    mail.setSubject(message.subject());
    mail.setText(message.text());
    mailSender.send(mail);
  }
}
