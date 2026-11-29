package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.domain.DomainEvent;

/**
 * Exit for domain events. The adapter behind it is the only place in the project that knows an
 * {@code ApplicationEventPublisher} (ADR 0003).
 */
public interface DomainEvents {

  void publish(DomainEvent domainEvent);
}
