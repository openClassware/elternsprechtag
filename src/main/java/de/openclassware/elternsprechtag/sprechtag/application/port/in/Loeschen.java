package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotLoeschbarException;
import java.util.UUID;

/**
 * Use case: löschen an Entwurf created by accident (`ABDECKUNG.md`, Phase 6, #132) — a clean-up
 * function for mistakes such as the duplicating produces with one click.
 */
public interface Loeschen {

  /**
   * A Sprechtag that does not exist (any more) is no error: whoever wanted the Löschen has reached
   * their goal.
   *
   * @throws SprechtagNotLoeschbarException if the Sprechtag is not an Entwurf or has changed since
   *     it was loaded
   */
  void loeschen(UUID id);
}
