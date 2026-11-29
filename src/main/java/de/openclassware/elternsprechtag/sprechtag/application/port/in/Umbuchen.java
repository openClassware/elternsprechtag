package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.BuchungAlreadyStorniertException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungNotFoundException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Use case: an existing Buchung is umgebucht by the Organizer to another buchbarer Slot <b>of the
 * same Lehrkraft</b> — Storno and new Buchung in one go (ADR 0005), so that the Familie never
 * stands there without a Termin. Only the time of day changes: Familie, Notiz and the frozen
 * Buchungsziel move unchanged from the old into the new Buchung, without another look into the
 * Schulorganisation — that way the Umbuchen also works for a Buchung on a Lehrauftrag stillgelegt
 * in the meantime. A change of the Lehrkraft is expressly <b>no</b> Umbuchen.
 */
public interface Umbuchen {

  /**
   * The buchbare Slots of the same Lehrkraft as the given Buchung, chronological — the offer of the
   * Umbuchen dialog. A read model like {@code ViewBuchungOptions}: it may be outdated, the decision
   * is made anew at the aggregate.
   *
   * @throws BuchungNotFoundException if the Buchung does not exist
   */
  List<SlotOption> buchbareSlots(UUID buchungId);

  /**
   * Carries out the Storno of the old Buchung and creates a new one at the Slot wished for, with
   * the same Buchungsziel, the same Familie and the same Notiz. The old Slot only becomes buchbar
   * once the new one is certain: if the new Buchung fails, the old Buchung stays in place
   * unchanged. At the end publishes exactly one {@link
   * de.openclassware.elternsprechtag.sprechtag.domain.BuchungenConfirmed} with the reason {@link
   * de.openclassware.elternsprechtag.sprechtag.domain.Reason#UMBUCHUNG} — the Familie gets a mail
   * that names the change, not the previous Buchungsbestätigung.
   *
   * @return the id of the new Buchung
   * @throws BuchungNotFoundException if the old Buchung does not exist
   * @throws BuchungAlreadyStorniertException if the old Buchung is no longer the active Buchung of
   *     its Termin — for example a second click from an old browser tab
   * @throws SprechtagNotVeroeffentlichtException if the Sprechtag of the old Buchung is not
   *     veröffentlicht
   * @throws TerminVergebenException if the Slot wished for has been vergeben in the meantime
   */
  UUID umbuchen(UmbuchenRequest request);

  /** A buchbarer Slot of the same Lehrkraft in the Umbuchen dialog. */
  record SlotOption(UUID terminId, LocalTime time) {}

  /** Which Buchung is to be umgebucht to which Slot of the same Lehrkraft. */
  record UmbuchenRequest(UUID buchungId, UUID newTerminId) {}
}
