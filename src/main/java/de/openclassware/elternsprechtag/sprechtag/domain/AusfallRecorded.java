package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.List;

/**
 * Operation-level domain event of an Ausfall bulk action (Issue #156): the Buchungen that were
 * storniert along with it — across any number of Termine of the same Lehrkraft.
 *
 * <p>Not raised by an aggregate, but bundled by the {@code RecordAusfall} use case from the
 * individual {@code Termin.markEntfallen} calls — like {@link ErinnerungDue} in a scheduler run,
 * only over a bulk action of the Organizer instead of over a time trigger.
 *
 * <p>{@code nachbuchbar} holds whether the Sprechtag still accepted Elternbuchungen at the time of
 * the Ausfall ({@link Sprechtag#acceptsElternBuchungen}). Only then does the message lead back into
 * the Buchung through the Zugangs-Link (Issue #109); after that the link would promise what the
 * page does not keep. The decision is made here, when writing — the dispatch only reads it off.
 */
public record AusfallRecorded(List<BuchungId> buchungen, boolean nachbuchbar)
    implements DomainEvent {

  public AusfallRecorded {
    buchungen = List.copyOf(buchungen);
    if (buchungen.isEmpty()) {
      throw new IllegalArgumentException("An Ausfall without a stornierte Buchung is not raised");
    }
  }
}
