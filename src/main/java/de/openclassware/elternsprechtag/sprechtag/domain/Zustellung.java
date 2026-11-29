package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * The outcome of a message to the Familie of a Buchung — at most one per {@link MailType} (Issue
 * #110). A new message of the same type replaces it.
 *
 * <p>An aggregate of its own and no inner entity of the {@link Buchung}: the dispatch writes back
 * asynchronously after the commit, exactly when the Organizer goes on working on the same {@link
 * Termin}. Inside the Termin, every remark would raise its version and in case of a conflict would
 * cost either the action of the Organizer or the remark — for a state for which the Termin protects
 * no invariant. The two are connected through the {@link BuchungId}.
 *
 * <p>Carries no personal Angaben; the Anonymisierung does not have to touch it.
 */
public final class Zustellung extends AggregateRoot {

  private final BuchungId buchung;
  private final MailType type;
  private final ZustellungResult result;
  private final LocalDateTime timestamp;

  private Zustellung(
      BuchungId buchung, MailType type, ZustellungResult result, LocalDateTime timestamp) {
    this.buchung = Objects.requireNonNull(buchung, "buchung");
    this.type = Objects.requireNonNull(type, "type");
    this.result = Objects.requireNonNull(result, "result");
    this.timestamp = Objects.requireNonNull(timestamp, "timestamp");
  }

  /** Records how the message of this type to the Familie of this Buchung turned out. */
  public static Zustellung record(
      BuchungId buchung, MailType type, ZustellungResult result, LocalDateTime timestamp) {
    return new Zustellung(buchung, type, result, timestamp);
  }

  /** Whether the Familie did not get this message — the occasion for the call. */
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
