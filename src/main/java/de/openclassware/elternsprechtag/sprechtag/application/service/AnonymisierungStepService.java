package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.Aufbewahrungsfrist;
import de.openclassware.elternsprechtag.sprechtag.domain.Pseudonymization;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The single steps of the Anonymisierung run, each in its <b>own</b> transaction ({@link
 * Propagation#REQUIRES_NEW}) and each at exactly one aggregate — called from {@code
 * AnonymisierenService}. That way "one transaction, one aggregate" (ADR 0005) still applies: a
 * Sprechtag with a hundred vergebene Termine means a hundred transactions and one for the remark.
 */
@RequiredArgsConstructor
@Service
class AnonymisierungStepService {

  private final Termine termine;
  private final Sprechtage sprechtage;

  /** Replaces the Familien of all Buchungen of a Termin. A second time merely overwrites again. */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  void terminAnonymisieren(TerminId id, Pseudonymization pseudonyme, LocalDateTime now) {
    Termin termin =
        termine
            .load(id)
            .orElseThrow(() -> new IllegalStateException("Termin not found: " + id.value()));
    if (termin.anonymisieren(pseudonyme, now)) {
      termine.save(termin);
    }
  }

  /**
   * Sets the remark at the Sprechtag — only once all its Termine are done.
   *
   * @return whether the remark was set; {@code false} if another run was faster
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  boolean recordAnonymisierung(
      SprechtagId id, Aufbewahrungsfrist aufbewahrungsfrist, LocalDateTime now) {
    Sprechtag sprechtag =
        sprechtage
            .load(id)
            .orElseThrow(
                () ->
                    new IllegalStateException("Sprechtag not found: " + id.value()));
    if (!sprechtag.recordAnonymisierung(aufbewahrungsfrist, now)) {
      return false;
    }
    sprechtage.save(sprechtag);
    return true;
  }
}
