package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;

/**
 * Wem die Buchung gilt — als <em>Stand zum Buchungszeitpunkt</em>, nicht als Verweis: Lehrkraft,
 * Klasse und Fach sind eingefroren, damit ein periodischer Import der Stammdaten die Auswertung
 * eines vergangenen Sprechtags nicht verändert (ADR 0003).
 *
 * <p>{@code herkunft} ist die {@link LehrauftragId}, aus der diese Angaben stammen — nur eine Spur,
 * keine Quelle. Verschwindet der Lehrauftrag, bleibt die Buchung vollständig.
 */
public record Buchungsziel(
    LehrauftragId origin,
    LehrkraftId lehrkraft,
    String lehrkraftName,
    String lehrkraftKuerzel,
    String klasse,
    String fach) {

  public Buchungsziel {
    Objects.requireNonNull(origin, "herkunft");
    Objects.requireNonNull(lehrkraft, "lehrkraft");
    lehrkraftName = required(lehrkraftName, "lehrkraftName");
    lehrkraftKuerzel = required(lehrkraftKuerzel, "lehrkraftKuerzel");
    klasse = required(klasse, "klasse");
    fach = required(fach, "fach");
  }

  private static String required(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("Pflichtangabe fehlt: " + field);
    }
    return value.trim();
  }
}
