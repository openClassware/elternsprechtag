package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typisierte Identität einer Klasse. Die Klasse selbst gehört der Schulorganisation — dieser Kontext
 * kennt von ihr nur die Id und liest ihren Namen über einen Port (ADR 0003).
 */
public record KlasseId(UUID value) {

  public KlasseId {
    Objects.requireNonNull(value, "wert");
  }

  public static KlasseId of(UUID value) {
    return new KlasseId(value);
  }
}
