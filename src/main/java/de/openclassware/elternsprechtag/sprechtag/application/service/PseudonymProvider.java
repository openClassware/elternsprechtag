package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.domain.Pseudonymization;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The one source of {@link Pseudonymization}s of the operation — with the replacement email from
 * {@code elternsprechtag.anonymisierung-email}.
 *
 * <p>Four use cases drop Angaben: the nightly run (#126), the Storno with entfernte Angaben, the
 * Umbuchen for the old Buchung and the single action of the Auswertung (#129). If all of them read
 * the property themselves, the Pseudonyme could drift apart.
 */
@Component
class PseudonymProvider {

  private final String replacementEmail;

  PseudonymProvider(@Value("${elternsprechtag.anonymisierung-email}") String replacementEmail) {
    // Once as a test: an address configured empty should make the start fail, not only the nightly
    // run.
    Pseudonymization.create(replacementEmail);
    this.replacementEmail = replacementEmail;
  }

  /** A new run with its own seed. One object per operation — it counts its numbers itself. */
  Pseudonymization newRun() {
    return Pseudonymization.create(replacementEmail);
  }
}
