package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagHasBuchungenException;
import java.util.UUID;

/**
 * Use case: take a Veröffentlichung back — for the Sprechtag that was veröffentlicht too early
 * (`ABDECKUNG.md` line 91).
 *
 * <p>The created Termine are discarded in doing so; after that the Rahmen is changeable again, and
 * the next Veröffentlichen calculates them anew.
 */
public interface RevertToEntwurf {

  /**
   * @throws SprechtagHasBuchungenException if a Buchung has already been made at this Sprechtag —
   *     then only the Absage leads on (`ABDECKUNG.md` line 92)
   */
  void revertToEntwurf(UUID id);
}
