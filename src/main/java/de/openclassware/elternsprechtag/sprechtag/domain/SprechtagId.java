package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typisierte Identität. Aggregate referenzieren einander ausschließlich über solche Ids, nie über
 * Objektnavigation (ADR 0003). Die Domäne vergibt sie selbst — nicht die Datenbank (ADR 0004).
 */
public record SprechtagId(UUID value) {

  public SprechtagId {
    Objects.requireNonNull(value, "wert");
  }

  public static SprechtagId generate() {
    return new SprechtagId(UUID.randomUUID());
  }

  public static SprechtagId of(UUID value) {
    return new SprechtagId(value);
  }
}
