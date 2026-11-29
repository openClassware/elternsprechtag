package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typisierte Identität. Aggregate referenzieren einander ausschließlich über solche Ids, nie über
 * Objektnavigation (ADR 0003). Die Domäne vergibt sie selbst — nicht die Datenbank (ADR 0004).
 */
public record LehrkraftId(UUID value) {

  public LehrkraftId {
    Objects.requireNonNull(value, "wert");
  }

  public static LehrkraftId generate() {
    return new LehrkraftId(UUID.randomUUID());
  }

  public static LehrkraftId of(UUID value) {
    return new LehrkraftId(value);
  }
}
