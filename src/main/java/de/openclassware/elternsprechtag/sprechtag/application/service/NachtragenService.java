package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen;
import de.openclassware.elternsprechtag.sprechtag.domain.Familie;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Commits a Nachtragen by the Organizer — to the domain the same operation as the submit by the
 * Eltern ({@link de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen}), only
 * started by someone else. The shared mechanics (loading aggregates, checking the Zeitkonflikt,
 * saving immediately, bundling domain events) lie in {@link BuchungsvorgangService}; this service
 * only carries the Nachtragen's own precondition: the Sprechtag must be veröffentlicht.
 *
 * <p>The check sits here and not merely in the user interface because the route is reachable by URL
 * for every Sprechtag status — exactly the argument from {@code StornierenService}. It runs
 * <b>before</b> the shared Zeitkonflikt check: a Nachtragen at a Sprechtag that is not
 * veröffentlicht is the more fundamental error, and the message should not be covered by the
 * Zeitkonflikt as soon as both apply at once.
 */
@RequiredArgsConstructor
@Service
class NachtragenService implements Nachtragen {

  private final BuchungsvorgangService buchungsvorgang;

  @Override
  @Transactional
  public int nachtragen(NachtragenRequest request) {
    Familie familie =
        new Familie(request.elternName(), request.schuelerName(), request.elternEmail());
    List<BuchungsvorgangService.Wunsch> wuensche = wuensche(request.wuensche());
    // Checked before any write — the rejection must not leave behind half a Buchung, a domain event
    // or a mail.
    checkVeroeffentlicht(wuensche);
    List<Termin> loaded = buchungsvorgang.loadAndCheckZeitkonflikt(wuensche);
    return buchungsvorgang.commit(familie, wuensche, loaded);
  }

  private void checkVeroeffentlicht(List<BuchungsvorgangService.Wunsch> wuensche) {
    for (Sprechtag sprechtag : buchungsvorgang.sprechtageOf(wuensche)) {
      if (sprechtag.status() != SprechtagStatus.VEROEFFENTLICHT) {
        throw new SprechtagNotVeroeffentlichtException(
            "Nachtragen only at a veröffentlichter Sprechtag, not at " + sprechtag.status());
      }
    }
  }

  private static List<BuchungsvorgangService.Wunsch> wuensche(List<NachtragenWunsch> wuensche) {
    return wuensche.stream()
        .map(
            wunsch ->
                new BuchungsvorgangService.Wunsch(
                    wunsch.lehrauftragId(), wunsch.terminId(), wunsch.notiz()))
        .toList();
  }
}
