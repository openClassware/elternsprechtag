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
 * Die Einzelschritte des Anonymisierungs-Laufs, jeder in seiner <b>eigenen</b> Transaktion
 * ({@link Propagation#REQUIRES_NEW}) und jeder an genau einem Aggregat — aufgerufen aus
 * {@code AnonymisierenService}. So bleibt es bei „eine Transaktion, ein Aggregat" (ADR 0005): Ein
 * Sprechtag mit hundert belegten Terminen sind hundert Transaktionen und eine für den Vermerk.
 */
@RequiredArgsConstructor
@Service
class AnonymisierungStepService {

  private final Termine termine;
  private final Sprechtage sprechtage;

  /** Ersetzt die Familien aller Buchungen eines Termins. Ein zweites Mal überschreibt nur erneut. */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  void terminAnonymisieren(TerminId id, Pseudonymization pseudonyme, LocalDateTime now) {
    Termin termin =
        termine
            .load(id)
            .orElseThrow(() -> new IllegalStateException("Termin nicht gefunden: " + id.value()));
    if (termin.anonymisieren(pseudonyme, now)) {
      termine.save(termin);
    }
  }

  /**
   * Setzt den Vermerk am Sprechtag — erst, wenn alle seine Termine durch sind.
   *
   * @return ob der Vermerk gesetzt wurde; {@code false}, wenn ein anderer Lauf schneller war
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  boolean recordAnonymisierung(
      SprechtagId id, Aufbewahrungsfrist aufbewahrungsfrist, LocalDateTime now) {
    Sprechtag sprechtag =
        sprechtage
            .load(id)
            .orElseThrow(
                () ->
                    new IllegalStateException("Sprechtag nicht gefunden: " + id.value()));
    if (!sprechtag.recordAnonymisierung(aufbewahrungsfrist, now)) {
      return false;
    }
    sprechtage.save(sprechtag);
    return true;
  }
}
