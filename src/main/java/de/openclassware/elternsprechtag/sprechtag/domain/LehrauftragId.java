package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typisierte Identität. Aggregate referenzieren einander ausschließlich über solche Ids, nie über
 * Objektnavigation (ADR 0003). Die Domäne vergibt sie selbst — nicht die Datenbank (ADR 0004).
 */
public record LehrauftragId(UUID value) {

  public LehrauftragId {
    Objects.requireNonNull(value, "wert");
  }

  public static LehrauftragId generate() {
    return new LehrauftragId(UUID.randomUUID());
  }

  public static LehrauftragId of(UUID value) {
    return new LehrauftragId(value);
  }
}
