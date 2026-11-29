package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typed identity. Aggregates reference each other exclusively through such ids, never through
 * object navigation (ADR 0003). The domain assigns them itself — not the database (ADR 0004).
 */
public record LehrauftragId(UUID value) {

  public LehrauftragId {
    Objects.requireNonNull(value, "value");
  }

  public static LehrauftragId generate() {
    return new LehrauftragId(UUID.randomUUID());
  }

  public static LehrauftragId of(UUID value) {
    return new LehrauftragId(value);
  }
}
