package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalTime;
import java.util.Objects;

/**
 * From when to when a Sprechtag runs — both required, the end after the start. A Sprechtag without
 * duration is none, and without this assurance the Slot calculation could not be ended sensibly.
 *
 * <p>Unlike {@link TimeRange}, the Zeitfenster carries no date: it describes the section of the
 * day, the date stands at the Sprechtag.
 */
public record Zeitfenster(LocalTime start, LocalTime end) {

  public Zeitfenster {
    Objects.requireNonNull(start, "start");
    Objects.requireNonNull(end, "end");
    if (!end.isAfter(start)) {
      throw new IllegalArgumentException(
          "The end must lie after the start: " + start + " – " + end);
    }
  }
}
