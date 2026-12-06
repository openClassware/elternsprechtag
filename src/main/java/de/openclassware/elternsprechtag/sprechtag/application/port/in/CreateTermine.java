package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import java.util.UUID;

/**
 * Use case: produce the Termine of a veröffentlichter Sprechtag — one set of Slots per
 * participating Lehrkraft that has none yet. Additive: existing Termine and Buchungen stay
 * untouched, which {@link SupplementTermine} builds on.
 *
 * <p>A use case of its own and no side branch of the Veröffentlichen: here two aggregates and the
 * Schulorganisation meet. And it is <b>idempotent</b> — a second call creates nothing new; only for
 * that reason does it do no harm that several write paths end up there.
 */
public interface CreateTermine {

  /**
   * @return the number of newly created Termine; {@code 0} if every participating Lehrkraft already has theirs or none
   *     of the participating Klassen has a Lehrauftrag
   */
  int createTermine(UUID sprechtagId);
}
