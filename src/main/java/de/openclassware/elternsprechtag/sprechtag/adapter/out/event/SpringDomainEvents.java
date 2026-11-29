package de.openclassware.elternsprechtag.sprechtag.adapter.out.event;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.DomainEvents;
import de.openclassware.elternsprechtag.sprechtag.domain.DomainEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * The exit for domain events — and the <b>only</b> place in the Sprechtag context that knows {@link
 * ApplicationEventPublisher} (ADR 0003).
 *
 * <p>The proven semantics stay with the receivers: {@code @TransactionalEventListener} with {@code
 * AFTER_COMMIT} plus {@code @Async}. If the transaction rolls back, nothing is delivered.
 */
@RequiredArgsConstructor
@Component
class SpringDomainEvents implements DomainEvents {

  private final ApplicationEventPublisher publisher;

  @Override
  public void publish(DomainEvent domainEvent) {
    publisher.publishEvent(domainEvent);
  }
}
