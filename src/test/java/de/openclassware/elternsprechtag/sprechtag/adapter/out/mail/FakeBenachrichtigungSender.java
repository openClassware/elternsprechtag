package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Test fake of the {@link BenachrichtigungSender} port: collects the messages handed over
 * (Empfänger, subject, text) and can simulate a delivery error for individual addresses in order to
 * check the best-effort behavior.
 */
class FakeBenachrichtigungSender implements BenachrichtigungSender {

  final List<Message> received = new ArrayList<>();
  /**
   * The failed deliveries, too — so that a test can distinguish "attempted, but failed" from "not
   * even attempted".
   */
  final List<Message> attempted = new ArrayList<>();
  final Set<String> failsFor = new HashSet<>();

  @Override
  public void send(Message message) {
    attempted.add(message);
    if (failsFor.contains(message.empfaenger())) {
      throw new RuntimeException("Zustellung failed: " + message.empfaenger());
    }
    received.add(message);
  }

  void reset() {
    received.clear();
    attempted.clear();
    failsFor.clear();
  }
}
