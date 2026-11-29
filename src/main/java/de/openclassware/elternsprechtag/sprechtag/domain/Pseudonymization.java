package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * The replacement values of an Anonymisierung run (Issue #126): <em>field identifier + seed of the
 * run + running number</em>, for example {@code Eltern-3f9a1c2e-001}. The {@link Familie} thereby
 * keeps its required fields — an aggregate with empty required Angaben would be a second model —,
 * but no longer carries anyone.
 *
 * <p>The seed is created once per run, the number counts up within the run. The values are thereby
 * distinguishable within a run, but allow no inference about the Familie. An object of this class
 * belongs to exactly one run; it is stateful and not thread-safe.
 *
 * <p>The e-mail is the same for all Buchungen and an operating setting — an address that accepts no
 * mail. The domain does not know it, it is handed it with every run.
 */
public final class Pseudonymization {

  private final String seed;
  private final String email;
  private int number;

  private Pseudonymization(String seed, String email) {
    this.seed = required(seed, "An Anonymisierung run needs a seed");
    this.email = required(email, "An Anonymisierung run needs a replacement e-mail");
  }

  /** A new run with a random seed. */
  public static Pseudonymization create(String email) {
    return new Pseudonymization(UUID.randomUUID().toString().substring(0, 8), email);
  }

  /** A run with a fixed seed — for tests. */
  public static Pseudonymization withSeed(String seed, String email) {
    return new Pseudonymization(seed, email);
  }

  /** The replacement Familie for the next Buchung of this run. */
  public Familie nextFamilie() {
    number++;
    String identifier = seed + "-" + String.format("%03d", number);
    return new Familie("Eltern-" + identifier, "Schueler-" + identifier, email);
  }

  private static String required(String value, String message) {
    Objects.requireNonNull(value, message);
    if (value.isBlank()) {
      throw new IllegalArgumentException(message);
    }
    return value;
  }

  public String seed() {
    return seed;
  }
}
