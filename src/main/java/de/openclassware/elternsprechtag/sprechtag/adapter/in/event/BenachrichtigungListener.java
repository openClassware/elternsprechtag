package de.openclassware.elternsprechtag.sprechtag.adapter.in.event;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.SendBenachrichtigungen;
import de.openclassware.elternsprechtag.sprechtag.domain.AusfallRecorded;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungenConfirmed;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungDue;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagAbgesagt;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * The entrance for the bundled domain events of the use cases: it passes each one on to the {@link
 * SendBenachrichtigungen} use case — only <em>after the commit</em> ({@link
 * TransactionPhase#AFTER_COMMIT}), so that the operation is committed before the dispatch begins
 * (it can never roll it back), and {@link Async} in a thread of its own, so that Organizer, Eltern
 * and scheduler get on at once without waiting for the mail server.
 *
 * <p>An inbound adapter like the scheduler: it drives a use case instead of fulfilling a port.
 * Deliberately a bean of its own, so that the call goes through the Spring proxy — only then does
 * {@code @Async} take effect at all.
 *
 * <p>The fine-grained domain events of the aggregates never reach this place; the use case of the
 * operation has pulled them and bundled them into exactly one domain event. A Familie with four
 * Termine therefore gets one mail, not four.
 */
@RequiredArgsConstructor
@Component
class BenachrichtigungListener {

  private final SendBenachrichtigungen sendBenachrichtigungen;

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  void onBuchungenConfirmed(BuchungenConfirmed domainEvent) {
    sendBenachrichtigungen.sendBuchungsbestaetigung(domainEvent);
  }

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  void onErinnerungDue(ErinnerungDue domainEvent) {
    sendBenachrichtigungen.sendErinnerung(domainEvent);
  }

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  void onSprechtagAbgesagt(SprechtagAbgesagt domainEvent) {
    sendBenachrichtigungen.sendAbsage(domainEvent);
  }

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  void onAusfallRecorded(AusfallRecorded domainEvent) {
    sendBenachrichtigungen.sendAusfall(domainEvent);
  }
}
