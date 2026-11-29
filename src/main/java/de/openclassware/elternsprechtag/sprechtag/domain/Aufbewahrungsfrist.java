package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * How long the personal Angaben of a Buchung are kept after the Sprechtag (Issue #126) — counted in
 * days from the {@link Sprechtag#endTime() end time}, not from a change of status. That way the
 * expiry is defined for every Sprechtag, including an abgesagter one, and does not depend on
 * whether a run came in time.
 *
 * <p>There is no Aufbewahrungsfrist of zero days: it would take the Auswertung away from the
 * Organizer before they have read it.
 */
public record Aufbewahrungsfrist(int days) {

  public Aufbewahrungsfrist {
    if (days < 1) {
      throw new IllegalArgumentException(
          "The Aufbewahrungsfrist is at least one day: " + days);
    }
  }

  public static Aufbewahrungsfrist ofDays(int days) {
    return new Aufbewahrungsfrist(days);
  }

  /**
   * Whether the Aufbewahrungsfrist for a Sprechtag with this end time has passed at the point in
   * time {@code now}.
   */
  public boolean isExpired(LocalDateTime endTime, LocalDateTime now) {
    return endTime.plusDays(days).isBefore(now);
  }

  /**
   * The last day on which the Angaben of a Sprechtag with this end time still exist — the advance
   * warning of the Sprechtag list (Issue #128).
   *
   * <p>At the start of this day the Aufbewahrungsfrist has not expired yet, at the start of the
   * following day it has. The date holds all day long because the Anonymisierung run runs <b>at
   * night</b>, before the time of day at which a Sprechtag ends: on this day {@link #isExpired}
   * only becomes true at the time of day of the end time. A run in the evening would find the data
   * due on the named day already.
   */
  public LocalDate availableUntil(LocalDateTime endTime) {
    return endTime.plusDays(days).toLocalDate();
  }

  /**
   * The latest Sprechtag date whose Aufbewahrungsfrist can have expired by {@code today} — the
   * coarse prefilter for the candidate search. The decision is made with {@link #isExpired}.
   */
  public LocalDate latestDateExpiredBy(LocalDate today) {
    return today.minusDays(days);
  }
}
