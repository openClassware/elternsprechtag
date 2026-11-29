package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Anonymisieren;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries;
import de.openclassware.elternsprechtag.sprechtag.domain.Aufbewahrungsfrist;
import de.openclassware.elternsprechtag.sprechtag.domain.Pseudonymization;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

/**
 * The daily Anonymisierung run (Issue #126). In two stages like every run in the project: {@link
 * SprechtagQueries} and {@link TerminQueries} deliver the candidates (may be outdated), the binding
 * decision is made at the aggregate.
 *
 * <p>Per Sprechtag, its Termine are anonymisiert and saved <em>first</em>, <em>afterwards</em> it
 * gets the {@code anonymisiertAm} remark. If a Termin fails, the remark is left out and the next
 * run repeats the whole Sprechtag — Pseudonyme that have already been put in are merely overwritten
 * once more. The run is therefore idempotent without a transaction ever comprising more than one
 * aggregate ({@link AnonymisierungStepService}).
 *
 * <p>Aufbewahrungsfrist and replacement email are operational settings ({@code
 * elternsprechtag.aufbewahrungsfrist-tage} through {@link AufbewahrungsfristConfig}, which the
 * Sprechtag list uses as well; {@code elternsprechtag.anonymisierung-email} through {@link
 * PseudonymProvider}). The Aufbewahrungsfrist counts from the end time of the Sprechtag, not from
 * the Abschluss (#124).
 */
@Service
@Slf4j
@RequiredArgsConstructor
class AnonymisierenService implements Anonymisieren {

  private final SprechtagQueries sprechtagQueries;
  private final TerminQueries terminQueries;
  private final Sprechtage sprechtage;
  private final AnonymisierungStepService steps;
  private final Aufbewahrungsfrist aufbewahrungsfrist;
  private final PseudonymProvider pseudonymProvider;

  @Override
  public int anonymisieren() {
    LocalDateTime now = LocalDateTime.now();
    Pseudonymization pseudonyme = pseudonymProvider.newRun();
    int anonymisiert = 0;
    LocalDate latestDate = aufbewahrungsfrist.latestDateExpiredBy(now.toLocalDate());
    for (SprechtagId id : sprechtagQueries.anonymisierungCandidates(latestDate)) {
      // Without the remark the Sprechtag stays due — in both error cases the next run tries it
      // again.
      try {
        if (sprechtagAnonymisieren(id, pseudonyme, now)) {
          anonymisiert++;
        }
      } catch (OptimisticLockingFailureException conflict) {
        log.warn("Anonymisierung of Sprechtag {} skipped: changed at the same time", id.value());
      } catch (RuntimeException e) {
        log.error("Anonymisierung of Sprechtag {} failed", id.value(), e);
      }
    }
    return anonymisiert;
  }

  private boolean sprechtagAnonymisieren(
      SprechtagId id, Pseudonymization pseudonyme, LocalDateTime now) {
    boolean due =
        sprechtage.load(id).map(s -> s.isAnonymisierungDue(aufbewahrungsfrist, now)).orElse(false);
    if (!due) {
      return false;
    }
    for (TerminId termin : terminQueries.withBuchungen(id)) {
      steps.terminAnonymisieren(termin, pseudonyme, now);
    }
    return steps.recordAnonymisierung(id, aufbewahrungsfrist, now);
  }
}
