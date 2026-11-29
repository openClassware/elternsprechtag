package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import java.util.UUID;

/**
 * Use case: create a new Sprechtag as an Entwurf. Every Sprechtag starts this way — it is
 * veröffentlicht through {@link Veroeffentlichen}, never by the creating itself.
 */
public interface CreateSprechtag {

  /**
   * @return the id of the new Sprechtag
   */
  UUID create(SprechtagForm form);

  /**
   * Creates and veröffentlicht in one go — the create button of the form. Both in <em>one</em>
   * transaction: if the Veröffentlichen fails, no half-created Entwurf remains.
   */
  Veroeffentlichen.Result createAndVeroeffentlichen(SprechtagForm form);
}
