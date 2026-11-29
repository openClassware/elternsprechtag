package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typed identity of a Klasse. The Klasse itself belongs to the Schulorganisation — this context
 * knows only its id and reads its name through a port (ADR 0003).
 */
public record KlasseId(UUID value) {

  public KlasseId {
    Objects.requireNonNull(value, "value");
  }

  public static KlasseId of(UUID value) {
    return new KlasseId(value);
  }
}
