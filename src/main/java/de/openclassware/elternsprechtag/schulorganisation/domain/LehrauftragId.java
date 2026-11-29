package de.openclassware.elternsprechtag.schulorganisation.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typed identity. Aggregates reference each other exclusively through such ids, never by object
 * navigation (ADR 0003). The domain assigns them itself, not the database (ADR 0004).
 *
 * <p>Shares its name with the {@code LehrauftragId} of the Sprechtag context and is a type of its
 * own all the same: the other context has its own view of the same term, and a shared type would be
 * a shared dependency.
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
