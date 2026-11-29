package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.List;
import java.util.Objects;

/**
 * Operation-level domain event: <em>one</em> Buchungsvorgang is committed. Carries only the
 * Buchungen of exactly this Buchungsvorgang — the dispatch hangs on it, and that is why a Familie
 * with four Termine gets one mail and not four (ADR 0003, ABDECKUNG.md line 261).
 *
 * <p>Not raised by an aggregate, but bundled by the use case from the pulled {@link
 * BuchungCreated}: the Buchungsvorgang comprises several Termine, no single aggregate knows it.
 *
 * <p>{@link Reason} says which operation that was — by it the mail side selects its opening
 * building block without touching the fine-grained aggregate events for it.
 */
public record BuchungenConfirmed(List<BuchungId> buchungen, Reason reason) implements DomainEvent {

  public BuchungenConfirmed {
    buchungen = List.copyOf(buchungen);
    if (buchungen.isEmpty()) {
      throw new IllegalArgumentException("An operation without a Buchung is not confirmed");
    }
    Objects.requireNonNull(reason, "reason");
  }
}
