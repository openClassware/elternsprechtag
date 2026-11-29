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
 * Schreibt einen Organizer-Nachtrag fest — fachlich derselbe Vorgang wie der Eltern-Submit ({@link
 * de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen}), nur von jemand anderem
 * angestoßen. Die geteilte Mechanik (Aggregate laden, Zeitkonflikt prüfen, sofort speichern,
 * Ereignisse bündeln) liegt in {@link BuchungsvorgangService}; dieser Service trägt nur die eigene
 * Vorbedingung des Nachtragens: Der Sprechtag muss veröffentlicht sein.
 *
 * <p>Die Prüfung sitzt hier und nicht bloß in der Oberfläche, weil die Route per URL für jeden
 * Sprechtag-Status erreichbar ist — genau das Argument aus {@code StornierenService}. Sie läuft
 * <b>vor</b> der geteilten Zeitkonflikt-Prüfung: Ein Nachtrag an einem nicht veröffentlichten
 * Sprechtag ist der grundsätzlichere Fehler, und die Meldung soll nicht vom Zeitkonflikt
 * überdeckt werden, sobald beides zugleich zutrifft.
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
    // Vor jedem Schreiben geprüft — die Ablehnung darf keine halbe Buchung, kein Ereignis und
    // keine Mail hinterlassen.
    checkVeroeffentlicht(wuensche);
    List<Termin> loaded = buchungsvorgang.loadAndCheckZeitkonflikt(wuensche);
    return buchungsvorgang.commit(familie, wuensche, loaded);
  }

  private void checkVeroeffentlicht(List<BuchungsvorgangService.Wunsch> wuensche) {
    for (Sprechtag sprechtag : buchungsvorgang.sprechtageOf(wuensche)) {
      if (sprechtag.status() != SprechtagStatus.VEROEFFENTLICHT) {
        throw new SprechtagNotVeroeffentlichtException(
            "Nachtrag nur an einem veröffentlichten Sprechtag, nicht bei " + sprechtag.status());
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
