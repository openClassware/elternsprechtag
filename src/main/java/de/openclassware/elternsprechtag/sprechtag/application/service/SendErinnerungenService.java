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
 * sie über {@link ErinnerungMarkingService} als erinnert und bündelt sie zu <em>einem</em>
 * {@link ErinnerungDue} für den Mailversand.
 *
 * <p>Zweistufig wie jede Query-dann-Aggregat-Regel im Projekt: {@link SprechtagQueries} und
 * {@link BuchungQueries} liefern die Kandidaten (dürfen veraltet sein), verbindlich geprüft und
 * geändert wird an jedem einzelnen {@code Termin}-Aggregat. Das Markieren selbst liegt in einer
 * eigenen Transaktion je Buchung ({@link ErinnerungMarkingService}), damit ein einzelner echter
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
class SendErinnerungenService implements SendErinnerungen {

  private final SprechtagQueries sprechtagQueries;
  private final BuchungQueries buchungQueries;
  private final ErinnerungMarkingService marking;
  private final DomainEvents domainEvents;

  @Override
  @Transactional
  public int sendErinnerungen() {
    LocalDate today = LocalDate.now();
    LocalDateTime now = LocalDateTime.now();
    List<BuchungId> reminded = new ArrayList<>();

    for (ErinnerungCandidate candidate : sprechtagQueries.withErinnerung()) {
      if (!candidate.erinnerungLeadTime().isDueOn(candidate.date(), today)) {
        continue;
      }
      for (BuchungId buchungId :
          buchungQueries.activeBuchungenWithoutErinnerung(candidate.id())) {
        try {
          marking.mark(buchungId, now).ifPresent(reminded::add);
        } catch (RuntimeException e) {
          log.warn(
              "Erinnerung an Buchung {} fehlgeschlagen: {}", buchungId.value(), e.getMessage());
        }
      }
    }

    if (!reminded.isEmpty()) {
      domainEvents.publish(new ErinnerungDue(reminded));
    }
    return reminded.size();
  }
}
