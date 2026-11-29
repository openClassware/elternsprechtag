package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Use case: the Sprechtage of the Organizer as a list — overview and management.
 *
 * <p>A read model: it comes into being from the query port of this context and the names of the
 * Klassen from the Schulorganisation, put together in Java. It may be outdated; every decision
 * based on it is checked anew at the aggregate when writing (ADR 0003).
 */
public interface ViewSprechtagOverview {

  /** All Sprechtage, ascending by date. */
  List<SprechtagRow> all();

  /**
   * A row of the overview — exactly what table and cards render. {@code location} may be {@code
   * null}; {@code klassen} are the names, alphabetical. {@code datenfrist} is {@code null} where
   * the Anonymisierung run never gets to: at Entwürfe and veröffentlichte ones.
   *
   * <p>{@code notReached} counts the messages that did not reach their Familie (Issue #110) — by
   * the same rule and in the same unit as the list in the Auswertung the notice leads to. {@code
   * 0}: no notice.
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
      List<String> klassen,
      Datenfrist datenfrist,
      int notReached) {}

  /**
   * The advance warning before the Anonymisierung (Issue #128): until when the personal Angaben of
   * an abgeschlossener or abgesagter Sprechtag still exist — or, after the run, since when they no
   * longer do. One field with {@link Type} instead of two dates: there is no "still there" and
   * "removed" at the same time.
   */
  record Datenfrist(Type type, LocalDate date) {

    public enum Type {
      /** {@code date} is the last day on which the Angaben certainly still exist. */
      AVAILABLE_UNTIL,
      /** {@code date} is the day on which the run anonymisiert the Sprechtag. */
      REMOVED_ON
    }
  }
}
