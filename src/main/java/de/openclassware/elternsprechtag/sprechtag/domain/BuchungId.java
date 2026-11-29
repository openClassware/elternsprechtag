package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typisierte Identität. Aggregate referenzieren einander ausschließlich über solche Ids, nie über
 * Objektnavigation (ADR 0003). Die Domäne vergibt sie selbst — nicht die Datenbank (ADR 0004).
 */
public record BuchungId(UUID value) {

  public BuchungId {
    Objects.requireNonNull(value, "wert");
  }

  public static BuchungId generate() {
    return new BuchungId(UUID.randomUUID());
  }

  public static BuchungId of(UUID value) {
    return new BuchungId(value);
  }
}
