package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.SendErinnerungen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.DomainEvents;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries.ErinnerungCandidate;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungDue;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Der tägliche Erinnerungs-Scheduler (Issue #107): findet die heute fälligen Buchungen, markiert
 * sie über {@link ErinnerungsMarkierungService} als erinnert und bündelt sie zu <em>einem</em>
 * {@link ErinnerungDue} für den Mailversand.
 *
 * <p>Zweistufig wie jede Query-dann-Aggregat-Regel im Projekt: {@link SprechtagQueries} und
 * {@link BuchungQueries} liefern die Kandidaten (dürfen veraltet sein), verbindlich geprüft und
 * geändert wird an jedem einzelnen {@code Termin}-Aggregat. Das Markieren selbst liegt in einer
 * eigenen Transaktion je Buchung ({@link ErinnerungsMarkierungService}), damit ein einzelner echter
 * Fehlschlag nicht den ganzen Lauf zurückrollt — ein Lauf, der an einer Buchung scheitert, soll
 * nicht hunderte andere Familien um ihre Erinnerung bringen.
 *
 * <p>Diese Methode selbst bleibt {@code @Transactional}, nicht für die Buchungen — die laufen in
 * ihrer eigenen —, sondern damit {@link DomainEvents#publish} innerhalb einer aktiven
 * Transaktion geschieht: Nur dann feuert der {@code @TransactionalEventListener(AFTER_COMMIT)} des
 * Mailversands.
 */
@RequiredArgsConstructor
@Service
@Slf4j
class ErinnernService implements SendErinnerungen {

  private final SprechtagQueries sprechtagAnsichten;
  private final BuchungQueries buchungsAnsichten;
  private final ErinnerungsMarkierungService markierung;
  private final DomainEvents ereignisse;

  @Override
  @Transactional
  public int sendErinnerungen() {
    LocalDate heute = LocalDate.now();
    LocalDateTime jetzt = LocalDateTime.now();
    List<BuchungId> erinnert = new ArrayList<>();

    for (ErinnerungCandidate kandidat : sprechtagAnsichten.withErinnerung()) {
      if (!kandidat.erinnerungLeadTime().isDueOn(kandidat.date(), heute)) {
        continue;
      }
      for (BuchungId buchungId :
          buchungsAnsichten.activeBuchungenWithoutErinnerung(kandidat.id())) {
        try {
          markierung.markiere(buchungId, jetzt).ifPresent(erinnert::add);
        } catch (RuntimeException e) {
          log.warn(
              "Erinnerung an Buchung {} fehlgeschlagen: {}", buchungId.value(), e.getMessage());
        }
      }
    }

    if (!erinnert.isEmpty()) {
      ereignisse.publish(new ErinnerungDue(erinnert));
    }
    return erinnert.size();
  }
}
