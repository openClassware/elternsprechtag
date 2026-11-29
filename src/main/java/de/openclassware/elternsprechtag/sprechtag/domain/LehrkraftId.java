package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typed identity. Aggregates reference each other exclusively through such ids, never through
 * object navigation (ADR 0003). The domain assigns them itself — not the database (ADR 0004).
 */
public record LehrkraftId(UUID value) {

  public LehrkraftId {
    Objects.requireNonNull(value, "value");
  }

  public static LehrkraftId generate() {
    return new LehrkraftId(UUID.randomUUID());
  }

  public static LehrkraftId of(UUID value) {
    return new LehrkraftId(value);
  }
}
