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
   * The Gesamtliste of the Lehraufträge, ascending by Klasse, then Fach, then the Lehrkraft's last
   * name. Active ones whose Lehrkraft, Klasse or Fach is stillgelegt are <b>included</b> — they are
   * not stillgelegt themselves, only {@linkplain LehrauftragItem#verdeckt() hidden}.
   */
  List<LehrauftragItem> lehrauftraege(LehrauftragSuche suche);

  /**
   * What the Lehrauftrag list is narrowed by. A record so that a further criterion (the page of a
   * Lehrkraft) joins as one more component and not as one more parameter.
   *
   * @param search part of Kürzel, first or last name (or both), Klasse or Fach name or Fach Kürzel,
   *     ignoring case; {@code null} or blank: no restriction
   * @param klasseId only this Klasse; {@code null}: any
   * @param fachId only this Fach; {@code null}: any
   * @param includeStillgelegt {@code false}: only the not stillgelegte Lehraufträge
   */
  record LehrauftragSuche(String search, UUID klasseId, UUID fachId, boolean includeStillgelegt) {}

  /** Which of the three references keeps an active Lehrauftrag from being offered. */
  enum Verdeckung {
    LEHRKRAFT,
    KLASSE,
    FACH
  }

  /**
   * A Lehrauftrag in the Gesamtliste.
   *
   * @param verdeckungen why it is hidden — in the fixed order Lehrkraft, Klasse, Fach; empty if
   *     nothing is
   */
  record LehrauftragItem(
      UUID id,
      String klasse,
      String fach,
      String kuerzel,
      String firstName,
      String lastName,
      boolean stillgelegt,
      List<Verdeckung> verdeckungen) {

    /** Active, but not offered, because an involved Lehrkraft, Klasse or Fach is stillgelegt. */
    public boolean verdeckt() {
      return !stillgelegt && !verdeckungen.isEmpty();
    }
  }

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
  List<LehrkraftLehrauftrag> lehrauftraegeOf(UUID lehrkraftId);

  /** A Lehrauftrag on the page of its Lehrkraft. */
  record LehrkraftLehrauftrag(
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
