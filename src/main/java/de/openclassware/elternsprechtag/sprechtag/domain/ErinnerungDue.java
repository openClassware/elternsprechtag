package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.List;

/**
 * Operation-level domain event of a scheduler run (Issue #107): exactly the Buchungen whose
 * Erinnerung was marked as sent in this run — across any number of Sprechtage and Familien. Carries
 * no {@link Reason}: the Erinnerung has only one single text.
 *
 * <p>Not raised by an aggregate, but bundled by the Erinnerung use case from the individual {@code
 * Termin.remindBuchung} calls — like {@link BuchungenConfirmed} in a Buchungsvorgang, only over the
 * whole run instead of over a single operation.
 */
public record ErinnerungDue(List<BuchungId> buchungen) implements DomainEvent {

  public ErinnerungDue {
    buchungen = List.copyOf(buchungen);
    if (buchungen.isEmpty()) {
      throw new IllegalArgumentException("A run without a Buchung to remind of is not raised");
    }
  }
}
