package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

/**
 * Port for sending exactly one Benachrichtigung to exactly one Empfänger. The port is <b>neutral
 * towards the reason</b>: it only transports Empfänger, subject and text and does not know what it
 * is about — subject and text come into being in the respective service (e.g. {@link
 * AbsageBenachrichtigungService}). That way a further mail type needs no second method at the port.
 *
 * <p>In production the {@link JavaMailBenachrichtigungSender} sends real mails as soon as SMTP is
 * configured; without configuration the logging stand-in only logs (no real SMTP).
 */
interface BenachrichtigungSender {

  /**
   * Complete contract between core logic and sender: a finished, worded message to one address. An
   * implementation needs no entities, repository access or knowledge of the reason whatsoever.
   */
  record Message(String empfaenger, String subject, String text) {}

  /**
   * Sends the message to the Empfänger. May throw a {@link RuntimeException} on delivery problems;
   * the calling core logic catches individual errors and carries on sending to the other Empfänger
   * best-effort.
   */
  void send(Message message);
}
