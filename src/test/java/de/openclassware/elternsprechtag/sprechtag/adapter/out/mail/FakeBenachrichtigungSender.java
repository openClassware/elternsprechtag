package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Test-Attrappe des {@link BenachrichtigungSender}-Ports: sammelt die übergebenen Nachrichten
 * (Empfänger, Betreff, Text) und kann für einzelne Adressen einen Zustellfehler simulieren, um das
 * Best-effort-Verhalten zu prüfen.
 */
class FakeBenachrichtigungSender implements BenachrichtigungSender {

  final List<Message> received = new ArrayList<>();
  /** Auch die gescheiterten Zustellungen — damit ein Test „versucht, aber fehlgeschlagen" von
   * „gar nicht erst versucht" unterscheiden kann. */
  final List<Message> attempted = new ArrayList<>();
  final Set<String> failsFor = new HashSet<>();

  @Override
  public void send(Message message) {
    attempted.add(message);
    if (failsFor.contains(message.empfaenger())) {
      throw new RuntimeException("Zustellung fehlgeschlagen: " + message.empfaenger());
    }
    received.add(message);
  }

  void reset() {
    received.clear();
    attempted.clear();
    failsFor.clear();
  }
}
