package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Der Ausgang einer Nachricht an die Familie einer Buchung — je {@link MailType} höchstens einer
 * (Issue #110). Eine neue Nachricht derselben Art ersetzt ihn.
 *
 * <p>Ein eigenes Aggregat und keine innere Entity der {@link Buchung}: Der Versand schreibt
 * asynchron nach dem Commit zurück, genau dann, wenn der Organizer am selben {@link Termin}
 * weiterarbeitet. Im Termin hübe jeder Vermerk dessen Version und kostete im Konfliktfall entweder
 * die Aktion des Organizers oder den Vermerk — für einen Stand, für den der Termin keine Invariante
 * schützt. Verbunden sind beide über die {@link BuchungId}.
 *
 * <p>Trägt keine personenbezogenen Angaben; die Anonymisierung muss es nicht anfassen.
 */
public final class Zustellung extends AggregateRoot {

  private final BuchungId buchung;
  private final MailType type;
  private final ZustellungResult result;
  private final LocalDateTime timestamp;

  private Zustellung(
      BuchungId buchung, MailType type, ZustellungResult result, LocalDateTime timestamp) {
    this.buchung = Objects.requireNonNull(buchung, "buchung");
    this.type = Objects.requireNonNull(type, "art");
    this.result = Objects.requireNonNull(result, "ergebnis");
    this.timestamp = Objects.requireNonNull(timestamp, "zeitpunkt");
  }

  /** Hält fest, wie die Nachricht dieser Art an die Familie dieser Buchung ausgegangen ist. */
  public static Zustellung record(
      BuchungId buchung, MailType type, ZustellungResult result, LocalDateTime timestamp) {
    return new Zustellung(buchung, type, result, timestamp);
  }

  /** Ob die Familie diese Nachricht nicht bekommen hat — der Anlass für den Anruf. */
  public boolean isFehlgeschlagen() {
    return result == ZustellungResult.FEHLGESCHLAGEN;
  }

  public BuchungId buchung() {
    return buchung;
  }

  public MailType type() {
    return type;
  }

  public ZustellungResult result() {
    return result;
  }

  public LocalDateTime timestamp() {
    return timestamp;
  }
}
