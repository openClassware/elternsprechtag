package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;

/**
 * Whom the Buchung is for — as the <em>state at the time of the Buchung</em>, not as a reference:
 * Lehrkraft, Klasse and Fach are frozen, so that a periodic import of the Stammdaten does not
 * change the Auswertung of a past Sprechtag (ADR 0003).
 *
 * <p>{@code origin} is the {@link LehrauftragId} these Angaben come from — only a trace, no source.
 * If the Lehrauftrag disappears, the Buchung stays complete.
 */
public record Buchungsziel(
    LehrauftragId origin,
    LehrkraftId lehrkraft,
    String lehrkraftName,
    String lehrkraftKuerzel,
    String klasse,
    String fach) {

  public Buchungsziel {
    Objects.requireNonNull(origin, "origin");
    Objects.requireNonNull(lehrkraft, "lehrkraft");
    lehrkraftName = required(lehrkraftName, "lehrkraftName");
    lehrkraftKuerzel = required(lehrkraftKuerzel, "lehrkraftKuerzel");
    klasse = required(klasse, "klasse");
    fach = required(fach, "fach");
  }

  private static String required(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " is required");
    }
    return value.trim();
  }
}
