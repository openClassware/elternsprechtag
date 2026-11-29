package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Query port of the Sprechtag side: handwritten SQL past the aggregates — the read path. The
 * overview of the Organizer shows dozens of Sprechtage; building it through aggregates would mean
 * loading each one individually.
 *
 * <p>The rows carry the Klassen only as a list of ids. The <em>names</em> of the Klassen belong to
 * the Schulorganisation, and no SQL joins across the context boundary (ADR 0003) — they are put
 * together in the use case.
 */
public interface SprechtagQueries {

  /** All Sprechtage, ascending by date. */
  List<SprechtagRow> all();

  /** The header data of a Sprechtag — what Auswertung, Buchung options and mail dispatch need. */
  Optional<Header> header(SprechtagId id);

  /**
   * Veröffentlichte Sprechtage with a lead time of the Erinnerung set — the candidates of a
   * scheduler run (Issue #107). Whether the lead time is due on exactly this day is decided by
   * {@link ErinnerungLeadTime#isDueOn}, not by this statement: the day logic is a domain rule, no
   * SQL filter.
   */
  List<ErinnerungCandidate> withErinnerung();

  /**
   * Veröffentlichte Sprechtage whose date does not lie after {@code today} — the candidates of an
   * Abschluss run (Issue #124). Whether the end time has really passed is decided by {@code
   * Sprechtag#abschliessenIfPast}, not by this statement.
   */
  List<SprechtagId> abschlussCandidates(LocalDate today);

  /**
   * Sprechtage not anonymisiert yet, except Entwürfe, whose date does not lie after {@code
   * latestDate} — the candidates of an Anonymisierung run (Issue #126). Whether the
   * Aufbewahrungsfrist has really passed, counted from the end time, is decided by {@code
   * Sprechtag#isAnonymisierungDue}, not by this statement.
   */
  List<SprechtagId> anonymisierungCandidates(LocalDate latestDate);

  /**
   * A row of the Organizer overview. {@code location} may be {@code null}; {@code anonymisiertAm}
   * is {@code null} as long as the Anonymisierung run has not fully dealt with the Sprechtag — the
   * list then still warns of it (Issue #128).
   */
  record SprechtagRow(
      UUID id,
      String title,
      LocalDate date,
      LocalTime start,
      LocalTime end,
      String location,
      SprechtagStatus status,
      String accessToken,
      List<UUID> klasseIds,
      LocalDateTime anonymisiertAm) {}

  /**
   * {@code location} may be {@code null}; {@code schulkontakt} is required at the Sprechtag.
   *
   * <p>The {@code status} is included because it decides whether the Auswertung offers a Storno
   * action at all. It may be outdated like every read model — the binding check happens at the
   * aggregate when writing.
   *
   * <p>{@code anonymisiertAm} is {@code null} as long as the Anonymisierung run has not fully dealt
   * with the Sprechtag (Issue #126); with it the Auswertung explains the Pseudonyme (#127).
   *
   * <p>{@code accessToken} is needed by the Ausfall mail for the Zugangs-Link (Issue #109).
   */
  record Header(
      SprechtagId id,
      String title,
      LocalDate date,
      String location,
      String schulkontakt,
      SprechtagStatus status,
      String accessToken,
      List<UUID> klasseIds,
      LocalDateTime anonymisiertAm) {}

  /**
   * A candidate for {@link #withErinnerung()} — date and lead time, the scheduler needs no more.
   */
  record ErinnerungCandidate(
      SprechtagId id, LocalDate date, ErinnerungLeadTime erinnerungLeadTime) {}
}
