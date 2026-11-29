package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typed identity. Aggregates reference each other exclusively through such ids, never through
 * object navigation (ADR 0003). The domain assigns them itself — not the database (ADR 0004).
 */
public record BuchungId(UUID value) {

  public BuchungId {
    Objects.requireNonNull(value, "value");
  }

  public static BuchungId generate() {
    return new BuchungId(UUID.randomUUID());
  }

  public static BuchungId of(UUID value) {
    return new BuchungId(value);
  }
}
