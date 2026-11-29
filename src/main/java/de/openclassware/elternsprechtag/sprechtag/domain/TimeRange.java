package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Die Lage eines Termins auf dem Zeitstrahl — Beginn und Ende, beides Pflicht. Das Ende muss nach
 * dem Beginn liegen; ein Termin ohne Dauer ist keiner.
 */
public record TimeRange(LocalDateTime start, LocalDateTime end) {

  public TimeRange {
    Objects.requireNonNull(start, "beginn");
    Objects.requireNonNull(end, "ende");
    if (!end.isAfter(start)) {
      throw new IllegalArgumentException(
          "Das Ende muss nach dem Beginn liegen: " + start + " – " + end);
    }
  }

  /** Die Uhrzeit des Beginns — das, was die Oberfläche als Slot-Zeit zeigt. */
  public LocalTime timeOfDay() {
    return start.toLocalTime();
  }
}
