package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.AngabenEntfernen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungNotFoundException;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Brings the Anonymisierung forward for a single Buchung (Issue #129). When that is possible is
 * decided by the {@link Termin}; the use case only reads the status of the Sprechtag and passes it
 * in.
 *
 * <p>The Sprechtag is read, only the Termin is changed — "one transaction, one aggregate" is upheld
 * (ADR 0005). Nothing is sent, there is no domain event.
 */
@RequiredArgsConstructor
@Service
class AngabenEntfernenService implements AngabenEntfernen {

  private final Termine termine;
  private final Sprechtage sprechtage;
  private final PseudonymProvider pseudonymProvider;

  @Override
  @Transactional
  public void angabenEntfernen(UUID buchungId) {
    BuchungId id = BuchungId.of(buchungId);
    Termin termin =
        termine
            .loadByBuchung(id)
            .orElseThrow(
                () -> new BuchungNotFoundException("Buchung not found: " + buchungId));
    Sprechtag sprechtag =
        sprechtage
            .load(termin.sprechtag())
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "Termin without a Sprechtag: " + termin.id().value()));

    boolean veroeffentlicht = sprechtag.status() == SprechtagStatus.VEROEFFENTLICHT;
    if (termin.angabenEntfernen(
        id, pseudonymProvider.newRun(), LocalDateTime.now(), veroeffentlicht)) {
      termine.save(termin);
    }
  }
}
