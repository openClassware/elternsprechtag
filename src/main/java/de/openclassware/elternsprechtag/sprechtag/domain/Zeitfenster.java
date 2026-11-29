package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalTime;
import java.util.Objects;

/**
 * Von wann bis wann ein Sprechtag läuft — beides Pflicht, das Ende nach dem Beginn. Ein Sprechtag
 * ohne Dauer ist keiner, und ohne diese Zusicherung ließe sich die Slot-Berechnung nicht sinnvoll
 * beenden.
 *
 * <p>Anders als {@link TimeRange} trägt das Zeitfenster kein Datum: Es beschreibt den Tagesabschnitt,
 * das Datum steht am Sprechtag.
 */
public record Zeitfenster(LocalTime start, LocalTime end) {

  public Zeitfenster {
    Objects.requireNonNull(start, "beginn");
    Objects.requireNonNull(end, "ende");
    if (!end.isAfter(start)) {
      throw new IllegalArgumentException(
          "Das Ende muss nach dem Beginn liegen: " + start + " – " + end);
    }
  }
}
