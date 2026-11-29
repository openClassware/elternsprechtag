package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Absagen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Abschliessen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.CreateTermine;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RevertToEntwurf;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Veroeffentlichen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.DomainEvents;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.DomainEvent;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagHasBuchungenException;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Die Statuswechsel eines Sprechtags: veröffentlichen, absagen, abschließen, zurücknehmen.
 *
 * <p>Was erlaubt ist, entscheidet das Aggregat — dieser Service führt nur die Folgen aus, die
 * außerhalb davon liegen: die Termine herstellen, die Termine verwerfen, die Ereignisse
 * veröffentlichen. Die Ereignisse werden dem Aggregat <em>nach</em> dem Speichern abgeholt; rollt
 * die Transaktion zurück, wird nie zugestellt.
 */
@RequiredArgsConstructor
@Slf4j
@Service
class SprechtagLebenszyklusService
    implements Veroeffentlichen, Absagen, Abschliessen, RevertToEntwurf {

  private final Sprechtage sprechtage;
  private final Termine termine;
  private final CreateTermine materialisieren;
  private final DomainEvents ereignisse;
  private final BuchungQueries buchungsAnsichten;
  private final SprechtagQueries sprechtagAnsichten;
  private final SprechtagAbschlussService abschluss;

  @Override
  @Transactional
  public Result veroeffentlichen(UUID id) {
    Sprechtag sprechtag = lade(id);
    sprechtag.veroeffentlichen();
    sprechtage.save(sprechtag);
    // Erst nach dem Speichern: Die Materialisierung lädt den Sprechtag erneut und soll ihn
    // veröffentlicht vorfinden — ein Aggregat ist nach dem Speichern verbraucht.
    int erzeugte = materialisieren.createTermine(id);
    veroeffentliche(sprechtag.pullDomainEvents());
    // Nicht verweigern, melden: Der Organizer soll sehen, dass der Link nicht bucht, und die Frist
    // im Formular anpassen können — oder bewusst nur nachtragen.
    return new Result(erzeugte, !sprechtag.acceptsElternBuchungen(LocalDateTime.now()));
  }

  @Override
  @Transactional
  public void absagen(UUID id) {
    Sprechtag sprechtag = lade(id);
    sprechtag.absagen();
    sprechtage.save(sprechtag);
    veroeffentliche(sprechtag.pullDomainEvents());
  }

  @Override
  @Transactional(readOnly = true)
  public long countAffectedEmpfaenger(UUID id) {
    return buchungsAnsichten.countActiveEmpfaenger(SprechtagId.of(id));
  }

  /**
   * Bewusst ohne umschließende Transaktion: Jeder Sprechtag wird in {@link SprechtagAbschlussService}
   * für sich abgeschlossen, ein Fehler bei einem lässt die übrigen stehen — der nächste Lauf holt
   * ihn nach. Der Abschluss meldet kein Ereignis; die Aufbewahrungsfrist (#126) läuft ab
   * {@link Sprechtag#endTime()}, nicht ab diesem Statuswechsel.
   */
  @Override
  public int abschliessenAllPast() {
    LocalDateTime jetzt = LocalDateTime.now();
    int abgeschlossen = 0;
    for (SprechtagId id : sprechtagAnsichten.abschlussCandidates(jetzt.toLocalDate())) {
      try {
        if (abschluss.schliesseAbWennVorbei(id, jetzt)) {
          abgeschlossen++;
        }
      } catch (OptimisticLockingFailureException konflikt) {
        // Der Organizer hat im selben Moment von Hand abgeschlossen oder abgesagt — erwartbar.
        log.warn("Abschluss von Sprechtag {} übersprungen: gleichzeitig geändert", id.value());
      } catch (RuntimeException e) {
        log.error("Abschluss von Sprechtag {} fehlgeschlagen", id.value(), e);
      }
    }
    return abgeschlossen;
  }

  @Override
  @Transactional
  public void revertToEntwurf(UUID id) {
    SprechtagId sprechtagId = SprechtagId.of(id);
    Sprechtag sprechtag = lade(id);
    // Ob gebucht wurde, steht in den Termin-Aggregaten; die Antwort geht als Frage ins Aggregat, die
    // Entscheidung fällt dort.
    sprechtag.revertToEntwurf(termine.wasGebucht(sprechtagId));
    sprechtage.save(sprechtag);
    // Die Termine verlieren mit der Veröffentlichung ihre Grundlage. Sie stehen zu lassen hieße,
    // beim nächsten Veröffentlichen auf Slots zu treffen, die zu einer alten Zeitstruktur gehören —
    // die Materialisierung ist idempotent und erzeugte dann gar nichts Neues.
    try {
      termine.deleteFor(sprechtagId);
    } catch (DataIntegrityViolationException gebucht) {
      // Zwischen der Frage oben und dem Löschen hier liegt keine Sperre über den Terminen: Eine
      // Familie kann in genau diesem Moment gebucht haben. Der Fremdschlüssel fängt das ab — und
      // fachlich ist es derselbe Fall, also bekommt der Organizer dieselbe Antwort.
      throw new SprechtagHasBuchungenException(
          "An diesem Sprechtag wurde soeben gebucht. Er lässt sich nicht mehr zum Entwurf "
              + "zurücknehmen — wer ihn nicht halten kann, sagt ihn ab.");
    }
    veroeffentliche(sprechtag.pullDomainEvents());
  }

  private void veroeffentliche(List<DomainEvent> gemeldete) {
    gemeldete.forEach(ereignisse::publish);
  }

  private Sprechtag lade(UUID id) {
    return sprechtage
        .load(SprechtagId.of(id))
        .orElseThrow(() -> new IllegalArgumentException("Sprechtag nicht gefunden: " + id));
  }
}
