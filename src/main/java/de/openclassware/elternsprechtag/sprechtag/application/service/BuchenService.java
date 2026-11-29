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
 * Schreibt einen Eltern-Submit fest — alles oder nichts. Die eigentliche Mechanik (Aggregate laden,
 * Zeitkonflikt prüfen, sofort speichern, Ereignisse bündeln) liegt in {@link
 * BuchungsvorgangService} und wird sich mit dem Organizer-Nachtrag geteilt; dieser Service trägt
 * nur die Vorbedingung des Eltern-Submits: Der Elternlink nimmt noch Buchungen an (Issue #122).
 *
 * <p>Die Prüfung sitzt hier und nicht nur beim Öffnen der Seite, weil zwischen Öffnen und Abschicken
 * Zeit vergeht: Der Anmeldeschluss kann verstreichen — bei Frist 0 mit dem Beginn des Sprechtags
 * (Issue #118) —, der Organizer kann absagen. Sie läuft wie im {@code NachtragenService} <b>vor</b>
 * der Zeitkonflikt-Prüfung — die geschlossene Anmeldung ist der grundsätzlichere Fehler.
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
    // Vor jedem Schreiben geprüft — die Ablehnung darf keine halbe Buchung, kein Ereignis und
    // keine Mail hinterlassen.
    checkElternBuchungOpen(wuensche);
    List<Termin> loaded = buchungsvorgang.loadAndCheckZeitkonflikt(wuensche);
    return buchungsvorgang.commit(familie, wuensche, loaded);
  }

  private void checkElternBuchungOpen(List<BuchungsvorgangService.Wunsch> wuensche) {
    LocalDateTime now = LocalDateTime.now();
    for (Sprechtag sprechtag : buchungsvorgang.sprechtageOf(wuensche)) {
      if (!sprechtag.acceptsElternBuchungen(now)) {
        throw new ElternBuchungClosedException(
            "Der Elternlink nimmt keine Buchung mehr an — Status "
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
