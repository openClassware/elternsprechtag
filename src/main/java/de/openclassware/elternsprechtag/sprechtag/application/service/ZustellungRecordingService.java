package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Benachrichtigungen.Dispatch;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Zustellungen;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.MailType;
import de.openclassware.elternsprechtag.sprechtag.domain.Zustellung;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records the outcome of a dispatch — in a transaction of its <b>own</b> ({@link
 * Propagation#REQUIRES_NEW}), called from {@link SendBenachrichtigungenService}.
 *
 * <p>The reason for the transaction of its own: sending hangs on {@code
 * @TransactionalEventListener(AFTER_COMMIT)}. If it exceptionally runs in the thread of the
 * operation (without {@code @Async}, as in the tests), that operation's transaction is committed
 * but still bound; merely joining in would write into it and be lost silently.
 *
 * <p>One timestamp for the whole dispatch: all Buchungen of a message share it, and by it the read
 * side recognizes what one message was.
 */
@RequiredArgsConstructor
@Service
class ZustellungRecordingService {

  private final Zustellungen zustellungen;

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  void record(MailType type, List<Dispatch> dispatches) {
    LocalDateTime now = LocalDateTime.now();
    List<Zustellung> recorded = new ArrayList<>();
    for (Dispatch dispatch : dispatches) {
      for (BuchungId buchung : dispatch.buchungen()) {
        recorded.add(Zustellung.record(buchung, type, dispatch.result(), now));
      }
    }
    zustellungen.save(recorded);
  }
}
