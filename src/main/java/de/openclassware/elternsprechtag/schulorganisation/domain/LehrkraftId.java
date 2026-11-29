package de.openclassware.elternsprechtag.schulorganisation.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Typisierte Identität. Aggregate referenzieren einander ausschließlich über solche Ids, nie über
 * Objektnavigation (ADR 0003). Die Domäne vergibt sie selbst — nicht die Datenbank (ADR 0004).
 *
 * <p>Namensgleich zur {@code LehrkraftId} des Sprechtag-Kontexts und trotzdem ein eigener Typ: Der
 * andere Kontext hat seine eigene Sicht auf denselben Begriff, und ein geteilter Typ wäre eine
 * geteilte Abhängigkeit.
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
