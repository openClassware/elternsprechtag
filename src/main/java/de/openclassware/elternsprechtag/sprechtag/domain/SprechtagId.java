package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typed identity. Aggregates reference each other exclusively through such ids, never through
 * object navigation (ADR 0003). The domain assigns them itself — not the database (ADR 0004).
 */
public record SprechtagId(UUID value) {

  public SprechtagId {
    Objects.requireNonNull(value, "value");
  }

  public static SprechtagId generate() {
    return new SprechtagId(UUID.randomUUID());
  }

  public static SprechtagId of(UUID value) {
    return new SprechtagId(value);
  }
}
