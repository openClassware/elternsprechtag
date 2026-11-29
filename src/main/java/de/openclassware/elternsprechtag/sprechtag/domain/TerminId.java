package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typed identity. Aggregates reference each other exclusively through such ids, never through
 * object navigation (ADR 0003). The domain assigns them itself — not the database (ADR 0004).
 */
public record TerminId(UUID value) {

  public TerminId {
    Objects.requireNonNull(value, "value");
  }

  public static TerminId generate() {
    return new TerminId(UUID.randomUUID());
  }

  public static TerminId of(UUID value) {
    return new TerminId(value);
  }
}
