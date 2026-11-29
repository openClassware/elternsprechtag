package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen;
import de.openclassware.elternsprechtag.sprechtag.domain.ElternBuchungClosedException;
import de.openclassware.elternsprechtag.sprechtag.domain.Familie;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Commits a submit by the Eltern — all or nothing. The actual mechanics (loading aggregates,
 * checking the Zeitkonflikt, saving immediately, bundling domain events) lie in {@link
 * BuchungsvorgangService} and are shared with the Nachtragen by the Organizer; this service only
 * carries the precondition of the submit by the Eltern: the Zugangs-Link still accepts Buchungen
 * (Issue #122).
 *
 * <p>The check sits here and not only where the page is opened because time passes between opening
 * and submitting: the Anmeldeschluss can pass — with Anmeldefrist 0 at the start of the Sprechtag
 * (Issue #118) —, the Organizer can absagen. As in {@code NachtragenService} it runs <b>before</b>
 * the Zeitkonflikt check — the closed Anmeldung is the more fundamental error.
 */
@RequiredArgsConstructor
@Service
class BuchenService implements Buchen {

  private final BuchungsvorgangService buchungsvorgang;

  @Override
  @Transactional
  public int buchen(BuchungRequest request) {
    Familie familie =
        new Familie(request.elternName(), request.schuelerName(), request.elternEmail());
    List<BuchungsvorgangService.Wunsch> wuensche = wuensche(request.wuensche());
    // Checked before any write — the rejection must not leave behind half a Buchung, a domain event
    // or a mail.
    checkElternBuchungOpen(wuensche);
    List<Termin> loaded = buchungsvorgang.loadAndCheckZeitkonflikt(wuensche);
    return buchungsvorgang.commit(familie, wuensche, loaded);
  }

  private void checkElternBuchungOpen(List<BuchungsvorgangService.Wunsch> wuensche) {
    LocalDateTime now = LocalDateTime.now();
    for (Sprechtag sprechtag : buchungsvorgang.sprechtageOf(wuensche)) {
      if (!sprechtag.acceptsElternBuchungen(now)) {
        throw new ElternBuchungClosedException(
            "The Zugangs-Link no longer accepts a Buchung — status "
                + sprechtag.status()
                + ", Anmeldeschluss "
                + sprechtag.anmeldeschluss());
      }
    }
  }

  private static List<BuchungsvorgangService.Wunsch> wuensche(List<BuchungsWunsch> wuensche) {
    return wuensche.stream()
        .map(
            wunsch ->
                new BuchungsvorgangService.Wunsch(
                    wunsch.lehrauftragId(), wunsch.terminId(), wunsch.notiz()))
        .toList();
  }
}
