package de.openclassware.elternsprechtag.schulorganisation.application.port.in;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The read side of this context to the outside — <b>the only way</b> for the Sprechtag context to
 * reach Stammdaten (ADR 0003, checked by ArchUnit).
 *
 * <p>This context has no web adapter: everything with a user interface belongs to the Sprechtag.
 * What stands here is therefore exactly what is needed over there, and nothing beyond it — a query
 * kept in stock would be a promise nobody redeems.
 *
 * <p>The boundary goes through Java, not through SQL: <b>no statement joins across it</b>. Whoever
 * wants to show Slots and Lehrkräfte together fetches both separately and puts them together in the
 * use case.
 *
 * <p>Ids are deliberately bare {@link UUID}s here instead of typed ids: the typed ids of the two
 * contexts are different types for the same term, and passing one of them across the boundary would
 * be exactly the shared dependency that must not exist.
 */
public interface Stammdaten {

  /**
   * The active Lehraufträge of a Klasse, ascending by Fach name — per entry the Lehrkraft and their
   * Fach.
   *
   * <p>From this the Sprechtag context answers both things it asks for: <em>which Lehrkräfte</em>
   * are attached to a Klasse (the first entry per Lehrkraft) and <em>which Fächer</em> a Lehrkraft
   * teaches there (all their entries). Two separate queries for that would be the same set of rows
   * twice, folded once per viewing direction — and the folding belongs where it is decided what is
   * displayed.
   *
   * <p><b>Open for the import:</b> stillgelegte ones drop out here, even in the middle of a
   * Sprechtag that is already veröffentlicht. The Termine of a Lehrkraft stillgelegt this way would
   * then stay created, but would disappear from the Buchung view — their free Slots would no longer
   * be buchbar. Today this cannot happen, because nobody carries out a Stilllegen; what should
   * happen on Stilllegen during a running Sprechtag will be decided with the import (#140).
   */
  List<LehrauftragSnapshot> lehrauftraegeByKlasse(UUID klasseId);

  /**
   * The snapshot of a Lehrauftrag — what a Buchung freezes as its Buchungsziel.
   *
   * <p>Returns it <b>even when stillgelegt</b>: an Auswertung of the last school year must stay
   * readable, even if the Lehrauftrag is no longer on offer.
   */
  Optional<LehrauftragSnapshot> lehrauftrag(UUID lehrauftragId);

  /** The Klassen a Sprechtag can select from — active, ascending by name. */
  List<KlasseOption> selectableKlassen();

  /**
   * All Klassen, <b>including stillgelegte</b>, ascending by name.
   *
   * <p>The second list of Klassen is no duplicate but the difference between "what may a new
   * Sprechtag invite" and "what is the Klasse called that this Sprechtag has invited". Without it,
   * the Stilllegen of a Klasse would tear the name away from an already
   * veröffentlichter Sprechtag — in the Organizer's overview and in the Eltern's
   * selection of the Klasse.
   */
  List<KlasseOption> allKlassen();

  /** A Lehrauftrag with the resolved names. Flat: the foreign context gets text, no aggregates. */
  record LehrauftragSnapshot(
      UUID id,
      UUID lehrkraftId,
      String kuerzel,
      String firstName,
      String lastName,
      String klasse,
      String fach) {}

  /** A selectable Klasse — id and display name, no view needs more. */
  record KlasseOption(UUID id, String name) {}
}
