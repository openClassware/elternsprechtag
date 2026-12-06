package de.openclassware.elternsprechtag.schulorganisation.application.port.in;

import java.util.List;
import java.util.Optional;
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

  /**
   * The Fächer for the maintenance list, ascending by name.
   *
   * @param search part of the name or the Kürzel, ignoring case; {@code null} or blank: no
   *     restriction
   * @param includeStillgelegt {@code false}: only the active ones
   */
  List<FachItem> faecher(String search, boolean includeStillgelegt);

  /**
   * The Lehrkräfte for the maintenance list, ascending by last name, then first name.
   *
   * @param search part of the Kürzel, first name or last name, ignoring case; {@code null} or
   *     blank: no restriction
   * @param includeStillgelegt {@code false}: only the active ones
   */
  List<LehrkraftItem> lehrkraefte(String search, boolean includeStillgelegt);

  /** One Lehrkraft for their page, <b>even if stillgelegt</b>; empty if there is none. */
  Optional<LehrkraftItem> lehrkraft(UUID id);

  /**
   * The active Lehraufträge of a Lehrkraft for their page, ascending by Fach name, then Klasse
   * name. <b>Hidden ones are included</b> (Klasse or Fach stillgelegt), flagged on the item — the
   * Organizer is to see why Eltern do not get them offered. Stillgelegte Lehraufträge are not
   * listed. Unknown Lehrkraft: empty list.
   */
  List<LehrauftragItem> lehrauftraege(UUID lehrkraftId);

  /** A Lehrauftrag on the page of its Lehrkraft. */
  record LehrauftragItem(
      UUID id,
      UUID fachId,
      String fach,
      boolean fachStillgelegt,
      UUID klasseId,
      String klasse,
      boolean klasseStillgelegt) {}

  /** A Lehrkraft in the maintenance list. */
  record LehrkraftItem(
      UUID id, String firstName, String lastName, String kuerzel, boolean stillgelegt) {}

  /** A Fach in the maintenance list. */
  record FachItem(UUID id, String name, String kuerzel, boolean stillgelegt) {}

  /** A Klasse in the maintenance list. */
  record KlasseItem(UUID id, String name, boolean stillgelegt) {}
}
