package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.MailType;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Use case: the Termin plan of a Sprechtag per Lehrkraft involved — the Auswertung view of the
 * Organizer.
 */
public interface ViewAuswertung {

  /** Empty Optional if the Sprechtag does not exist. */
  Optional<SprechtagAuswertung> viewAuswertung(UUID sprechtagId);

  /**
   * Header data plus one Termin plan per Lehrkraft involved. The plans are sorted alphabetically by
   * the last name of the Lehrkraft.
   *
   * <p>The {@code status} is included so that it can be derived from it whether the view offers a
   * Storno action. The <em>decision</em> is made by the presenter, not by the view — and it only
   * becomes binding in the {@link Stornieren} use case anyway.
   *
   * <p>{@code anonymisiertAm} is the day on which the Anonymisierung run replaced the personal
   * Angaben, or {@code null} as long as that has not happened (Issue #127). Only the day: the
   * nightly time of day of the run tells the Organizer nothing.
   *
   * <p>{@code notReached} is the work list for the telephone (Issue #110): one entry per message a
   * Familie did not get, sorted by point in time. Empty if everything went out.
   */
  record SprechtagAuswertung(
      String title,
      LocalDate date,
      SprechtagStatus status,
      LocalDate anonymisiertAm,
      List<LehrkraftPlan> plans,
      List<NotReached> notReached) {}

  /**
   * A message that did not reach its Familie. Structured the way the school office works: per
   * message, not per Lehrkraft. A message is for one Schüler at one address (ADR 0007); Schüler and
   * Klasse are enough to look the Familie up in the school administration. {@code elternNames}
   * stays a list because a Nachtragen for the same Schüler can spell the name differently.
   *
   * <p>The address stands only here and only for failed ones: a typing error in it is the most
   * frequent reason, and the school office should be able to see it.
   */
  record NotReached(
      MailType type,
      LocalDateTime timestamp,
      String email,
      String schuelerName,
      String klasse,
      List<String> elternNames) {}

  /**
   * Termin plan of a Lehrkraft: display name/Kürzel, number of active Buchungen and the rows in
   * chronological order. A Lehrkraft without a Buchung has {@code count == 0} and an empty list of
   * rows.
   *
   * <p>{@code entfallenCount} is the number of their entfallene Termine at this Sprechtag (Issue
   * #160). As long as the Lehrkraft has a Lehrauftrag in a participating Klasse or is known from at
   * least one (even stornierte) Buchung, they stay visible here after a full-day Ausfall and carry
   * the notice. A Lehrkraft without a Lehrauftrag and without ever having had a Buchung simply has
   * no display name — only the Schulorganisation or a frozen Buchung provides it, never the Termin
   * alone.
   *
   * <p>{@code rows} are the Zusagen that hold, {@code count} counts exactly them. {@code
   * stornierte} stand separately and likewise chronologically beside them (Issue #129): they do not
   * count towards the plan, but stay reachable so that their Angaben can be entfernt at the request
   * of the Familie.
   */
  record LehrkraftPlan(
      UUID lehrkraftId,
      String kuerzel,
      String displayName,
      int count,
      int entfallenCount,
      List<BuchungRow> rows,
      List<BuchungRow> stornierte) {}

  /**
   * A Buchung row in the Termin plan of a Lehrkraft. Klasse and Fach are the frozen state of the
   * Buchung, not today's Lehrauftrag — an import must not change the Auswertung of a past
   * Sprechtag.
   *
   * <p>The {@code buchungId} is the identity of the row: only with it can the user interface relate
   * an action — Storno, Umbuchen, entfernen of Angaben — to exactly this Buchung.
   *
   * <p>{@code anonymisiertAm} is the day on which the Angaben of the Familie were dropped, or
   * {@code null} as long as they still stand there (Issue #129). Only the day, as at the Sprechtag.
   *
   * <p>{@code entfallen} means: the Termin of the row is entfallen — a stornierte Buchung on it was
   * taken back by the Ausfall of the Lehrkraft, not by the Familie.
   */
  record BuchungRow(
      UUID buchungId,
      LocalTime startTime,
      String schuelerName,
      String klasse,
      String fach,
      String elternName,
      String notiz,
      boolean storniert,
      boolean entfallen,
      LocalDate anonymisiertAm) {}
}
