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
 * The daily Erinnerung scheduler (Issue #107): finds the Buchungen due today, marks them as
 * reminded through {@link ErinnerungMarkingService} and bundles them into <em>one</em> {@link
 * ErinnerungDue} for sending mail.
 *
 * <p>In two stages like every query-then-aggregate rule in the project: {@link SprechtagQueries}
 * and {@link BuchungQueries} deliver the candidates (may be outdated), the binding check and change
 * happen at every single {@code Termin} aggregate. The marking itself lies in a transaction of its
 * own per Buchung ({@link ErinnerungMarkingService}), so that a single genuine failure does not
 * roll back the whole run — a run that fails at one Buchung should not cost hundreds of other
 * Familien their Erinnerung.
 *
 * <p>This method itself stays {@code @Transactional}, not for the Buchungen — those run in their
 * own —, but so that {@link DomainEvents#publish} happens within an active transaction: only then
 * does the {@code @TransactionalEventListener(AFTER_COMMIT)} of the mail dispatch fire.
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
              "Erinnerung for Buchung {} failed: {}", buchungId.value(), e.getMessage());
        }
      }
    }

    if (!reminded.isEmpty()) {
      domainEvents.publish(new ErinnerungDue(reminded));
    }
    return reminded.size();
  }
}
