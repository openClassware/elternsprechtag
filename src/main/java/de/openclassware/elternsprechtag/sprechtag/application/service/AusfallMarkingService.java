package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungStorniert;
import de.openclassware.elternsprechtag.sprechtag.domain.DomainEvent;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lässt genau einen Termin entfallen — in seiner <b>eigenen</b> Transaktion
 * ({@link Propagation#REQUIRES_NEW}), aufgerufen aus der Sammelaktion in
 * {@code RecordAusfallService}. Gleicher Grund wie bei {@code ErinnerungMarkingService}: Ein
 * Ausfall betrifft unter Umständen ein Dutzend Termine in einer Schleife; ohne eigene Transaktion
 * teilten sie sich eine, und ein einzelner echter Fehlschlag risse bereits festgeschriebene Termine
 * beim Commit wieder zurück.
 */
@RequiredArgsConstructor
@Service
class AusfallMarkingService {

  private final Termine termine;

  /** Die Buchung, die dabei mit-storniert wurde — leer, wenn der Termin keine aktive Buchung trug. */
  record Result(Optional<BuchungId> stornierteBuchung) {}

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  Optional<Result> recordAusfall(TerminId terminId) {
    Termin termin =
        termine
            .load(terminId)
            .orElseThrow(
                () ->
                    new IllegalStateException("Termin nicht gefunden: " + terminId.value()));
    if (!termin.markEntfallen()) {
      // Bereits entfallen — kein Fehler, der Aufrufer geht einfach zum nächsten Termin über.
      return Optional.empty();
    }
    termine.save(termin);
    // Abgeholt und größtenteils verworfen: Nur die mit-stornierte Buchung wandert weiter, sie
    // entscheidet über den Mailversand. Das begleitende TerminEntfallen benachrichtigt niemanden —
    // es existiert für die Aggregat-Invariante und ihre Tests (TerminTest), nicht für einen
    // Listener. Dasselbe Muster wie in StornierenService: ohne dieses Abholen bliebe die Meldung im
    // Puffer eines Aggregats liegen, das ohnehin verbraucht ist.
    BuchungId stornierteBuchung = null;
    for (DomainEvent domainEvent : termin.pullDomainEvents()) {
      if (domainEvent instanceof BuchungStorniert storniert) {
        stornierteBuchung = storniert.buchung();
      }
    }
    return Optional.of(new Result(Optional.ofNullable(stornierteBuchung)));
  }
}
