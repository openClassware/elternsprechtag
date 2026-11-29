package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Umbuchen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.DomainEvents;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries.SlotRow;
import de.openclassware.elternsprechtag.sprechtag.domain.Reason;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungAlreadyStorniertException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungNotFoundException;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungenConfirmed;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Umbuchen of a Buchung to another buchbarer Slot of the same Lehrkraft — Storno and new Buchung in
 * one go (ADR 0005). No case for {@link BuchungsvorgangService}: the mechanism shared there only
 * does the Buchen, here a Storno at an aggregate of its own is added, and the Buchungsziel is not
 * resolved anew but taken over from the old Buchung.
 *
 * <p><b>The order decides.</b> First the new Slot is gebucht and saved immediately — only once it
 * is certain is the old one storniert. If the new Buchung fails, the old Buchung stays untouched;
 * if saving the Storno fails, the whole transaction rolls back and takes the new Buchung just saved
 * back with it. That way the Familie never ends up without a Termin.
 */
@RequiredArgsConstructor
@Service
class UmbuchenService implements Umbuchen {

  private final Termine termine;
  private final Sprechtage sprechtage;
  private final TerminQueries terminQueries;
  private final DomainEvents domainEvents;
  private final PseudonymProvider pseudonymProvider;

  @Override
  @Transactional(readOnly = true)
  public List<SlotOption> buchbareSlots(UUID buchungId) {
    Termin oldTermin =
        termine
            .loadByBuchung(BuchungId.of(buchungId))
            .orElseThrow(
                () -> new BuchungNotFoundException("Buchung not found: " + buchungId));
    UUID lehrkraft = oldTermin.lehrkraft().value();
    // The existing Slot query of the Eltern view, narrowed down here in Java to one Lehrkraft — no
    // new SQL, no new query port.
    return terminQueries.slots(oldTermin.sprechtag()).stream()
        .filter(SlotRow::buchbar)
        .filter(slot -> slot.lehrkraftId().equals(lehrkraft))
        .map(slot -> new SlotOption(slot.terminId(), slot.time()))
        .toList();
  }

  @Override
  @Transactional
  public UUID umbuchen(UmbuchenRequest request) {
    BuchungId oldId = BuchungId.of(request.buchungId());
    Termin oldTermin =
        termine
            .loadByBuchung(oldId)
            .orElseThrow(
                () ->
                    new BuchungNotFoundException("Buchung not found: " + request.buchungId()));

    // The same precondition as with the Storno and checked here for the same reason: the Auswertung
    // route is reachable by URL for every Sprechtag status.
    Sprechtag sprechtag =
        sprechtage
            .load(oldTermin.sprechtag())
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "Termin without a Sprechtag: " + oldTermin.id().value()));
    if (sprechtag.status() != SprechtagStatus.VEROEFFENTLICHT) {
      throw new SprechtagNotVeroeffentlichtException(
          "Umbuchen only at a veröffentlichter Sprechtag, not at " + sprechtag.status());
    }

    // The same check as with the Storno: only the currently active Buchung of its Termin may be
    // umgebucht — a second click from an old browser tab should not silently umbuchen a Buchung
    // that by now is a different one.
    Optional<Buchung> active = oldTermin.activeBuchung();
    if (active.isEmpty() || !active.get().id().equals(oldId)) {
      throw new BuchungAlreadyStorniertException(
          "Buchung is not the active Buchung of its Termin: " + request.buchungId());
    }
    Buchung oldBuchung = active.get();

    Termin newTermin =
        termine
            .load(TerminId.of(request.newTerminId()))
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Termin not found: " + request.newTerminId()));

    LocalDateTime now = LocalDateTime.now();
    BuchungId newId;
    try {
      // The Buchungsziel comes unchanged from the old Buchung — not fetched anew from the
      // Schulorganisation. A Lehrauftrag stillgelegt in the meantime therefore does not block the
      // Umbuchen.
      newId =
          newTermin.buchen(
              oldBuchung.familie(), oldBuchung.buchungsziel(),
              oldBuchung.notiz().orElse(null),
              now);
      // Save immediately so that a version conflict occurs here and the old Buchung stays untouched
      // — following the same pattern as in BuchungsvorgangService.
      termine.save(newTermin);
    } catch (OptimisticLockingFailureException conflict) {
      throw new TerminVergebenException("The selected Termin has just become vergeben.");
    }

    oldTermin.stornieren(oldId);
    // The Angaben live on in the new Buchung; the old one would merely stay as a duplicate with
    // names that the switch "Stornierte anzeigen" would bring up again (Issue #129).
    oldTermin.angabenEntfernen(oldId, pseudonymProvider.newRun(), now, true);
    try {
      termine.save(oldTermin);
    } catch (OptimisticLockingFailureException conflict) {
      // Between loading and stornieren someone else got to the same Buchung — to the domain the
      // same case as with the Storno. The transaction rolls back completely, including the new
      // Buchung just saved.
      throw new BuchungAlreadyStorniertException(
          "Buchung has just been changed from elsewhere: " + request.buchungId());
    }
    // The domain event of the Storno is discarded as with the plain Storno — only the new Buchung
    // is confirmed.
    oldTermin.pullDomainEvents();

    List<BuchungId> gebucht = BuchungsvorgangService.createdBuchungen(newTermin);
    domainEvents.publish(new BuchungenConfirmed(gebucht, Reason.UMBUCHUNG));
    return newId.value();
  }
}
