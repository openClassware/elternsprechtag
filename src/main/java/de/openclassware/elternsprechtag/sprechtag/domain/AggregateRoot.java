package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Common base of the aggregate roots: they collect what has happened in them and hand it out
 * exactly once.
 *
 * <p>The aggregate does <em>not</em> publish itself — it knows no publisher. The use case pulls
 * after saving ({@link #pullDomainEvents()}), bundles and hands over to the domain event port. If
 * the transaction rolls back, nothing is ever bundled and nothing is ever published.
 */
public abstract class AggregateRoot {

  private final List<DomainEvent> domainEvents = new ArrayList<>();

  protected void raise(DomainEvent domainEvent) {
    domainEvents.add(Objects.requireNonNull(domainEvent, "domainEvent"));
  }

  /**
   * Hands out the raised domain events and empties the buffer — a second call returns nothing. That
   * pulling happens exactly once is the guarantee the bundling in the use case rests on: otherwise
   * a Familie would get its Buchungsbestätigung twice.
   */
  public List<DomainEvent> pullDomainEvents() {
    List<DomainEvent> pulled = List.copyOf(domainEvents);
    domainEvents.clear();
    return pulled;
  }
}
