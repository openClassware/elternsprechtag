package de.openclassware.elternsprechtag.schulorganisation.application.port.out;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The read path into the database: handwritten SQL over the Stammdaten tables, past the aggregates
 * (ADR 0003/0004).
 *
 * <p>Loading four aggregates individually to show one Lehrauftrag with names would be four queries
 * for one line of text. The price of this second way is that the read models may be outdated —
 * without consequences here: whoever makes a Buchung based on them checks again at the Termin
 * aggregate when writing anyway, and the Buchungsziel is frozen in the same moment.
 */
public interface StammdatenQueries {

  /**
   * The active Lehraufträge of a Klasse, ascending by Fach name. Unknown or stillgelegte Klasse:
   * empty list.
   */
  List<LehrauftragData> lehrauftraegeByKlasse(UUID klasseId);

  /**
   * A single Lehrauftrag, <b>even if it is stillgelegt</b>. A Buchung refers to it, and a Buchung
   * must stay readable after the Lehrauftrag has been taken off the offer.
   */
  Optional<LehrauftragData> lehrauftrag(UUID lehrauftragId);

  /** The active Klassen, ascending by name. */
  List<KlasseData> activeKlassen();

  /**
   * All Klassen, <b>including stillgelegte</b>, ascending by name — to resolve the name of a Klasse
   * that takes part in an existing Sprechtag. A stillgelegte Klasse is no longer selectable, but a
   * Sprechtag that has already invited it must be able to go on naming it.
   */
  List<KlasseData> allKlassen();

  /**
   * The Klassen of the maintenance list, ascending by name.
   *
   * @param search part of the name, ignoring case; {@code null} or blank: no restriction. The
   *     characters of the SQL pattern language have no special meaning in it.
   * @param includeStillgelegt {@code false}: only the active ones
   */
  List<KlasseListData> searchKlassen(String search, boolean includeStillgelegt);

  record KlasseListData(UUID id, String name, boolean stillgelegt) {}

  /**
   * The Fächer of the maintenance list, ascending by name.
   *
   * @param search part of the name or the Kürzel, ignoring case; {@code null} or blank: no
   *     restriction. The characters of the SQL pattern language have no special meaning in it.
   * @param includeStillgelegt {@code false}: only the active ones
   */
  List<FachListData> searchFaecher(String search, boolean includeStillgelegt);

  /**
   * The Lehrkräfte of the maintenance list, ascending by last name, then first name.
   *
   * @param search part of the Kürzel, first name or last name, ignoring case; {@code null} or
   *     blank: no restriction. The characters of the SQL pattern language have no special meaning
   *     in it.
   * @param includeStillgelegt {@code false}: only the active ones
   */
  List<LehrkraftListData> searchLehrkraefte(String search, boolean includeStillgelegt);

  /** One Lehrkraft, <b>even if stillgelegt</b>. */
  Optional<LehrkraftListData> lehrkraft(UUID id);

  /**
   * The active Lehraufträge of a Lehrkraft, <b>including those hidden</b> by a stillgelegte Klasse
   * or Fach, ascending by Fach name, then Klasse name.
   */
  List<LehrkraftLehrauftragData> lehrauftraegeOfLehrkraft(UUID lehrkraftId);

  record LehrkraftLehrauftragData(
      UUID id,
      UUID fachId,
      String fach,
      boolean fachStillgelegt,
      UUID klasseId,
      String klasse,
      boolean klasseStillgelegt) {}

  record LehrkraftListData(
      UUID id, String firstName, String lastName, String kuerzel, boolean stillgelegt) {}

  record FachListData(UUID id, String name, String kuerzel, boolean stillgelegt) {}

  /**
   * The Lehraufträge of the Gesamtliste, ascending by Klasse, Fach and last name of the Lehrkraft.
   * Stillgelegt Lehrkraft, Klasse or Fach do <b>not</b> remove an active Lehrauftrag — they are
   * reported per row.
   *
   * @param search part of Kürzel, first or last name (or both), Klasse name, Fach name or Fach
   *     Kürzel, ignoring case; {@code null} or blank: no restriction. The characters of the SQL
   *     pattern language have no special meaning in it.
   * @param klasseId only this Klasse; {@code null}: any
   * @param fachId only this Fach; {@code null}: any
   * @param includeStillgelegt {@code false}: only the not stillgelegte Lehraufträge
   */
  List<LehrauftragListData> searchLehrauftraege(
      String search, UUID klasseId, UUID fachId, boolean includeStillgelegt);

  record LehrauftragListData(
      UUID id,
      String klasse,
      String fach,
      String kuerzel,
      String firstName,
      String lastName,
      boolean stillgelegt,
      boolean lehrkraftStillgelegt,
      boolean klasseStillgelegt,
      boolean fachStillgelegt) {}

  /**
   * A Lehrauftrag, flat and without an object graph — the way a foreign context needs it. First
   * name and last name are kept apart because the Auswertung sorts by last name.
   */
  record LehrauftragData(
      UUID id,
      UUID lehrkraftId,
      String kuerzel,
      String firstName,
      String lastName,
      String klasse,
      String fach) {}

  record KlasseData(UUID id, String name) {}
}
