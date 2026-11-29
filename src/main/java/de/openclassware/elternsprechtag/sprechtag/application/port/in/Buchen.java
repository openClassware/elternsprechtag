package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.ElternBuchungClosedException;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import java.util.List;
import java.util.UUID;

/**
 * Use case: commit a Buchungsvorgang. The only entrance to the Buchen — presenters call it, never a
 * repository.
 *
 * <p>The request comes in with raw {@link UUID}s because it originates from the user interface; the
 * typed ids of the domain come into being behind it.
 */
public interface Buchen {

  /**
   * Commits the Buchungsvorgang as N Buchungen — <b>all or nothing</b>. If even one Slot is no
   * longer to be had, the entire transaction rolls back, no domain event is published and {@link
   * TerminVergebenException} is thrown. Returns the number of gebuchte Termine.
   *
   * @throws ElternBuchungClosedException if the Anmeldeschluss of a Termin wished for has passed or
   *     its Sprechtag is not (or no longer) veröffentlicht — then nothing is written
   */
  int buchen(BuchungRequest request);

  /**
   * A single Termin wished for: which Lehrauftrag (Klasse+Fach+Lehrkraft) at which Slot — together
   * with the Notiz meant for exactly this Lehrkraft. {@code notiz} may be {@code null}.
   */
  record BuchungsWunsch(UUID lehrauftragId, UUID terminId, String notiz) {}

  /** A complete submit by the Eltern: Angaben about the Familie plus all selected Fach Slots. */
  record BuchungRequest(
      String elternName, String schuelerName, String elternEmail, List<BuchungsWunsch> wuensche) {}
}
