package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.RahmenFrozenException;
import de.openclassware.elternsprechtag.sprechtag.domain.StatusTransitionException;
import java.util.Optional;
import java.util.UUID;

/**
 * Use case: edit an existing Sprechtag — load the form and write it back.
 *
 * <p>What can still be changed in doing so is decided by the aggregate: title, location, notice
 * text, Schulkontakt, lead time of the Erinnerung and Anmeldefrist until the final state, date,
 * Zeitfenster, Slotdauer and Klassen only in the Entwurf. The Access-Token never.
 */
public interface EditSprechtag {

  /** Empty Optional if the Sprechtag does not exist. */
  Optional<SprechtagForm> loadForm(UUID id);

  /**
   * Writes the form back. The status stays as it is — it is changed exclusively through the use
   * cases intended for that.
   *
   * @throws RahmenFrozenException on a change to the Rahmen of a veröffentlichter Sprechtag
   * @throws StatusTransitionException on an abgesagter or abgeschlossener Sprechtag
   */
  void edit(UUID id, SprechtagForm form);
}
