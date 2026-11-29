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
 * Hält den Ausgang eines Versands fest — in einer <b>eigenen</b> Transaktion
 * ({@link Propagation#REQUIRES_NEW}), aufgerufen aus {@link SendBenachrichtigungenService}.
 *
 * <p>Der Grund für die eigene Transaktion: Der Versand hängt an
 * {@code @TransactionalEventListener(AFTER_COMMIT)}. Läuft er ausnahmsweise im Thread des Vorgangs
 * (ohne {@code @Async}, wie in den Tests), ist dessen Transaktion zwar committet, aber noch gebunden;
 * ein bloßes Mitmachen schriebe in sie hinein und ginge still verloren.
 *
 * <p>Ein Zeitpunkt für den ganzen Versand: Alle Buchungen einer Nachricht teilen ihn, und daran
 * erkennt die Leseseite, was eine Nachricht war.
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
