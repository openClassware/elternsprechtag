package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Die Ersatzwerte eines Anonymisierungslaufs (Issue #126): <em>Feldkennung + Seed des Laufs +
 * laufende Nummer</em>, etwa {@code Eltern-3f9a1c2e-001}. Die {@link Familie} behält so ihre
 * Pflichtfelder — ein Aggregat mit leeren Pflichtangaben wäre ein zweites Modell —, trägt aber
 * niemanden mehr.
 *
 * <p>Der Seed entsteht je Lauf einmal, die Nummer zählt innerhalb des Laufs hoch. Die Werte sind
 * damit innerhalb eines Laufs unterscheidbar, lassen aber keinen Rückschluss auf die Familie zu. Ein
 * Objekt dieser Klasse gehört genau einem Lauf; es ist zustandsbehaftet und nicht threadsicher.
 *
 * <p>Die E-Mail ist für alle Buchungen dieselbe und Betriebseinstellung — eine Adresse, die keine
 * Post annimmt. Die Domäne kennt sie nicht, sie bekommt sie mit jedem Lauf übergeben.
 */
public final class Pseudonymization {

  private final String seed;
  private final String email;
  private int number;

  private Pseudonymization(String seed, String email) {
    this.seed = required(seed, "Ein Anonymisierungslauf braucht einen Seed");
    this.email = required(email, "Ein Anonymisierungslauf braucht eine Ersatz-E-Mail");
  }

  /** Ein neuer Lauf mit zufälligem Seed. */
  public static Pseudonymization create(String email) {
    return new Pseudonymization(UUID.randomUUID().toString().substring(0, 8), email);
  }

  /** Ein Lauf mit festem Seed — für Tests. */
  public static Pseudonymization withSeed(String seed, String email) {
    return new Pseudonymization(seed, email);
  }

  /** Die Ersatz-Familie für die nächste Buchung dieses Laufs. */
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
