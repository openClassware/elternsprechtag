package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;

/**
 * The real mail adapter as the one fulfilling the {@code Benachrichtigungen} port — with all four
 * services, because {@link MailBenachrichtigungen} needs them together — and below it the {@link
 * FakeBenachrichtigungSender fake sender} instead of SMTP. Belongs to the {@code Core} of {@code
 * SprechtagContextTestConfig}, not to its full variant: that would bring along a second one
 * fulfilling the port.
 */
@TestConfiguration
@Import({
  MailBenachrichtigungen.class,
  BuchungsbestaetigungService.class,
  ErinnerungBenachrichtigungService.class,
  AbsageBenachrichtigungService.class,
  AusfallBenachrichtigungService.class,
  FakeBenachrichtigungSender.class,
  BenachrichtigungTextConfig.class
})
class MailDispatchTestConfig {}
