package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

/**
 * The position of a Termin on the timeline — start and end, both required. The end must lie after
 * the start; a Termin without duration is none.
 */
public record TimeRange(LocalDateTime start, LocalDateTime end) {

  public TimeRange {
    Objects.requireNonNull(start, "start");
    Objects.requireNonNull(end, "end");
    if (!end.isAfter(start)) {
      throw new IllegalArgumentException(
          "The end must lie after the start: " + start + " – " + end);
    }
  }

  /** The time of day of the start — what the user interface shows as the Slot time. */
  public LocalTime timeOfDay() {
    return start.toLocalTime();
  }
}
