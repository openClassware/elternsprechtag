package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import java.util.List;
import java.util.UUID;

/**
 * Use case: the Organizer ergänzt the Termine of a veröffentlichter Sprechtag for Lehrkräfte who
 * joined after the Veröffentlichen — through a Lehrauftrag in a participating Klasse that was
 * erteilt later.
 *
 * <p>Nothing happens by itself: the Sprechtag learns nothing of changes to the Stammdaten. Until
 * the Organizer acts, such a Lehrkraft has no Termine and is offered to nobody — neither to the
 * Eltern nor at the Nachtragen. Existing Termine and Buchungen stay untouched.
 */
public interface SupplementTermine {

  /**
   * The participating Lehrkräfte of this Sprechtag that have no Termin yet, by last name. Empty for
   * every Sprechtag that is not veröffentlicht — a read model that may be outdated.
   */
  List<LehrkraftRef> lehrkraefteWithoutTermine(UUID sprechtagId);

  /**
   * Creates the Slots of exactly those Lehrkräfte. Idempotent: a second call creates nothing.
   *
   * @return the number of newly created Termine
   */
  int supplementTermine(UUID sprechtagId);

  /** A Lehrkraft as the Organizer is told about them. */
  record LehrkraftRef(UUID id, String name) {}
}
