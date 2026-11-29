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
 * Marks exactly one Buchung as reminded — in its <b>own</b> transaction ({@link
 * Propagation#REQUIRES_NEW}), called from the scheduler run in {@code SendErinnerungenService}.
 *
 * <p>The reason for the transaction of its own: a run may remind hundreds of Buchungen in one loop.
 * Without this separation they would share one database transaction, and a single genuine SQL error
 * (deadlock, broken connection) would mark it as rollback-only — every Buchung already marked in
 * the same run would be lost on commit, silently and without an error outside the log file. With
 * {@code REQUIRES_NEW} every Buchung commits on its own; a failure with one Familie leaves the
 * others untouched.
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
                    new IllegalStateException("Buchung without a Termin: " + buchungId.value()));
    if (!termin.remindBuchung(buchungId, now)) {
      // Storniert between reading the read model and loading the aggregate, or another run was
      // faster — no error.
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
