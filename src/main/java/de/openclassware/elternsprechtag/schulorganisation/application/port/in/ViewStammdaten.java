package de.openclassware.elternsprechtag.schulorganisation.application.port.in;

import java.util.List;
import java.util.UUID;

/**
 * The read side of the Stammdatenpflege: the lists the Organizer works with.
 *
 * <p>Not to be confused with {@link Stammdaten}: that one is the door of the Sprechtag and answers
 * what may be offered to Eltern. This one answers what there is to maintain — including what has
 * been stillgelegt, and in the shape a list needs it.
 */
public interface ViewStammdaten {

  /**
   * The Klassen for the maintenance list, ascending by name.
   *
   * @param search part of the name, ignoring case; {@code null} or blank: no restriction
   * @param includeStillgelegt {@code false}: only the active ones
   */
  List<KlasseItem> klassen(String search, boolean includeStillgelegt);

  /** A Klasse in the maintenance list. */
  record KlasseItem(UUID id, String name, boolean stillgelegt) {}
}
