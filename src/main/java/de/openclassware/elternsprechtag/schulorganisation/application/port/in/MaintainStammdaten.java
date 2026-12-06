package de.openclassware.elternsprechtag.schulorganisation.application.port.in;

import java.util.List;
import java.util.UUID;

/**
 * The write side of this context: create, update, stilllegen Stammdaten.
 *
 * <p><b>Today nobody calls it in operation.</b> It is the seam where the Stammdaten import will
 * dock — the import itself does not belong to this ticket (#140), its matching rules (recognition
 * by a foreign id, handling of records missing from the next export) will be decided once source
 * system and format are known. That the seam comes into being now all the same has a reason: it
 * lays down that Stammdaten are <em>stillgelegt</em> and not deleted, and that decision should not
 * be made by the import.
 *
 * <p>Until then the service tests are its only caller — they create their Stammdaten through these
 * ports, so that the way does not stay unused and thereby unchecked.
 *
 * <p><b>Why there is no {@code updateLehrauftrag}:</b> a Lehrauftrag is its triple of Lehrkraft,
 * Klasse and Fach. A different triple is a different Lehrauftrag — the old one is stillgelegt, the
 * new one erteilt. See {@code Lehrauftrag}.
 */
public interface MaintainStammdaten {

  UUID createLehrkraft(String firstName, String lastName, String kuerzel);

  /**
   * @throws de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumNotFoundException
   *     if the Lehrkraft does not exist
   * @throws
   *     de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumStillgelegtException if
   *     they are stillgelegt
   */
  void updateLehrkraft(UUID id, String firstName, String lastName, String kuerzel);

  /** Takes the Lehrkraft off the offer without deleting them. Called twice: unchanged. */
  void lehrkraftStilllegen(UUID id);

  /** Stilllegt all of them in one transaction — all or none; an unknown id changes nothing. */
  void lehrkraefteStilllegen(List<UUID> ids);

  /**
   * The way back out of Stilllegen: the same Lehrkraft with the same identity, and their
   * Lehraufträge are offered again. Called twice: unchanged.
   *
   * @throws de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException
   *     if an active Lehrkraft has taken the Kürzel in the meantime
   */
  void lehrkraftReaktivieren(UUID id);

  UUID createKlasse(String name);

  void updateKlasse(UUID id, String name);

  /** Takes the Klasse off the offer without deleting it. Called twice: unchanged. */
  void klasseStilllegen(UUID id);

  /** Stilllegt all of them in one transaction — all or none; an unknown id changes nothing. */
  void klassenStilllegen(List<UUID> ids);

  /**
   * The way back out of Stilllegen: the same Klasse with the same identity. Called twice:
   * unchanged.
   *
   * @throws de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException
   *     if an active Klasse has taken the name in the meantime
   */
  void klasseReaktivieren(UUID id);

  UUID createFach(String name, String kuerzel);

  void updateFach(UUID id, String name, String kuerzel);

  /** Takes the Fach off the offer without deleting it; its Lehraufträge stay, merely hidden. Called twice: unchanged. */
  void fachStilllegen(UUID id);

  /** Stilllegt all of them in one transaction — all or none; an unknown id changes nothing. */
  void faecherStilllegen(List<UUID> ids);

  /**
   * The way back out of Stilllegen: the same Fach with the same identity, and its Lehraufträge are
   * offered again. Called twice: unchanged.
   *
   * @throws de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException
   *     if an active Fach has taken the name or the Kürzel in the meantime
   */
  void fachReaktivieren(UUID id);

  /**
   * @throws de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException
   *     (feature {@code LEHRAUFTRAG}) if the triple already exists among the active Lehraufträge —
   *     not a {@code DuplicateKeyException}
   */
  UUID lehrauftragErteilen(UUID lehrkraftId, UUID klasseId, UUID fachId);

  /**
   * Erteilt one Fach to a Lehrkraft in several Klassen at once, the way the Lehrkraft page does.
   * Triples that already exist among the active Lehraufträge are skipped, not refused — so that a
   * selection can be repeated without risk. A Klasse listed twice counts once. All or none: an
   * error rolls back what came before it.
   */
  LehrauftraegeErteilt lehrauftraegeErteilen(UUID lehrkraftId, UUID fachId, List<UUID> klasseIds);

  /**
   * The outcome of {@link #lehrauftraegeErteilen}.
   *
   * @param neu how many Lehraufträge were newly erteilt
   * @param vorhanden how many were skipped because they were already active
   */
  record LehrauftraegeErteilt(int neu, int vorhanden) {}

  void lehrauftragStilllegen(UUID id);

  /** Stilllegt all of them in one transaction — all or none; an unknown id changes nothing. */
  void lehrauftraegeStilllegen(List<UUID> ids);

  /**
   * The way back out of Stilllegen — for the Schuljahreswechsel the other way round, too: what was
   * stillgelegt by mistake comes back. A Lehrauftrag comes back only while its Lehrkraft, Klasse and
   * Fach are active and the same triple is not already active. That check spans four aggregates and
   * therefore lies here.
   *
   * <p>A conflict is no failure: the Lehraufträge without one are reaktiviert, the others are
   * counted. An already active Lehrauftrag stays as it is and counts for nothing.
   *
   * @throws de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumNotFoundException
   *     if a Lehrauftrag does not exist — then nothing is changed
   */
  LehrauftraegeReaktiviert lehrauftraegeReaktivieren(List<UUID> ids);

  /**
   * What {@link #lehrauftraegeReaktivieren} did.
   *
   * @param reaktiviert brought back
   * @param bezugStillgelegt not brought back: Lehrkraft, Klasse or Fach is stillgelegt
   * @param bereitsAktiv not brought back: the same triple is active already
   */
  record LehrauftraegeReaktiviert(int reaktiviert, int bezugStillgelegt, int bereitsAktiv) {

    public int konflikte() {
      return bezugStillgelegt + bereitsAktiv;
    }
  }
}
