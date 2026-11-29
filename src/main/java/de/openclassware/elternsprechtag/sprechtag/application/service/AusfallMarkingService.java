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
 * Marks exactly one Termin as entfallen — in its <b>own</b> transaction ({@link
 * Propagation#REQUIRES_NEW}), called from the bulk action in {@code RecordAusfallService}. Same
 * reason as with {@code ErinnerungMarkingService}: an Ausfall may concern a dozen Termine in one
 * loop; without a transaction of their own they would share one, and a single genuine failure would
 * tear already committed Termine back on commit.
 */
@RequiredArgsConstructor
@Service
class AusfallMarkingService {

  private final Termine termine;

  /**
   * The Buchung that was storniert along with it — empty if the Termin carried no active Buchung.
   */
  record Result(Optional<BuchungId> stornierteBuchung) {}

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  Optional<Result> recordAusfall(TerminId terminId) {
    Termin termin =
        termine
            .load(terminId)
            .orElseThrow(
                () ->
                    new IllegalStateException("Termin not found: " + terminId.value()));
    if (!termin.markEntfallen()) {
      // Already entfallen — no error, the caller simply goes on to the next Termin.
      return Optional.empty();
    }
    termine.save(termin);
    // Pulled and mostly discarded: only the Buchung storniert along with it is passed on, it
    // decides about sending mail. The accompanying TerminEntfallen notifies nobody — it exists for
    // the aggregate invariant and its tests (TerminTest), not for a listener. The same pattern as
    // in StornierenService: without pulling here, what was raised would stay in the buffer of an
    // aggregate that is used up anyway.
    BuchungId stornierteBuchung = null;
    for (DomainEvent domainEvent : termin.pullDomainEvents()) {
      if (domainEvent instanceof BuchungStorniert storniert) {
        stornierteBuchung = storniert.buchung();
      }
    }
    return Optional.of(new Result(Optional.ofNullable(stornierteBuchung)));
  }
}
