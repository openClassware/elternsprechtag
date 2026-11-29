package de.openclassware.elternsprechtag.sprechtag.adapter.out.event;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.DomainEvents;
import de.openclassware.elternsprechtag.sprechtag.domain.DomainEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Der Ausgang für Domänen-Ereignisse — und die <b>einzige</b> Stelle im Sprechtag-Kontext, die
 * {@link ApplicationEventPublisher} kennt (ADR 0003).
 *
 * <p>Die erprobte Semantik bleibt bei den Empfängern: {@code @TransactionalEventListener} mit
 * {@code AFTER_COMMIT} plus {@code @Async}. Rollt die Transaktion zurück, wird nichts zugestellt.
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
