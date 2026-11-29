package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sets exactly one Sprechtag abgeschlossen if it is past — in its <b>own</b> transaction ({@link
 * Propagation#REQUIRES_NEW}), called from the Abschluss run in {@code SprechtagLifecycleService}.
 * The same reason as with {@code ErinnerungMarkingService}: a conflict at one Sprechtag — for
 * instance because the Organizer sets it abgeschlossen by hand at the same moment — should not roll
 * back the others of the run along with it.
 */
@RequiredArgsConstructor
@Service
class SprechtagAbschlussService {

  private final Sprechtage sprechtage;

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  boolean abschliessenIfPast(SprechtagId id, LocalDateTime now) {
    Sprechtag sprechtag =
        sprechtage
            .load(id)
            .orElseThrow(
                () ->
                    new IllegalStateException("Sprechtag not found: " + id.value()));
    if (!sprechtag.abschliessenIfPast(now)) {
      // Abgesagt or abgeschlossen by hand between reading the read model and loading the aggregate,
      // or the end time is still to come today — no error.
      return false;
    }
    sprechtage.save(sprechtag);
    return true;
  }
}
