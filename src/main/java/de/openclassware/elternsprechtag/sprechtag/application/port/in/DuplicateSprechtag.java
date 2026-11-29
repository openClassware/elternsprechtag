package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import java.util.UUID;

/**
 * Use case: copy a Sprechtag as a new Entwurf — the usual way to the Sprechtag of the next
 * half-year.
 */
public interface DuplicateSprechtag {

  /**
   * @return the id of the copy
   */
  UUID duplicate(UUID id);
}
