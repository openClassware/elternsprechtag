package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungReminded;
import de.openclassware.elternsprechtag.sprechtag.domain.DomainEvent;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Markiert genau eine Buchung als erinnert — in ihrer <b>eigenen</b> Transaktion
 * ({@link Propagation#REQUIRES_NEW}), aufgerufen aus dem Scheduler-Lauf in {@code SendErinnerungenService}.
 *
 * <p>Der Grund für die eigene Transaktion: Ein Lauf erinnert unter Umständen hunderte Buchungen in
 * einer Schleife. Ohne diese Trennung teilten sie sich eine Datenbank-Transaktion, und ein
 * einzelner echter SQL-Fehler (Deadlock, abgebrochene Verbindung) markierte diese als
 * rollback-only — jede bereits markierte Buchung desselben Laufs ginge beim Commit verloren, still
 * und ohne Fehler außerhalb der Logdatei. Mit {@code REQUIRES_NEW} committet jede Buchung für sich;
 * ein Fehlschlag bei einer Familie lässt die übrigen unberührt.
 */
@RequiredArgsConstructor
@Service
class ErinnerungMarkingService {

  private final Termine termine;

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  Optional<BuchungId> mark(BuchungId buchungId, LocalDateTime now) {
    Termin termin =
        termine
            .loadByBuchung(buchungId)
            .orElseThrow(
                () ->
                    new IllegalStateException("Buchung ohne Termin: " + buchungId.value()));
    if (!termin.remindBuchung(buchungId, now)) {
      // Zwischen Lesen des Read-Modells und Laden des Aggregats storniert, oder ein anderer Lauf
      // war schneller — kein Fehler.
      return Optional.empty();
    }
    termine.save(termin);
    for (DomainEvent domainEvent : termin.pullDomainEvents()) {
      if (domainEvent instanceof BuchungReminded reminded) {
        return Optional.of(reminded.buchung());
      }
    }
    return Optional.empty();
  }
}
