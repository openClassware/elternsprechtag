package de.openclassware.elternsprechtag.sprechtag.adapter.in.scheduler;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.SendErinnerungen;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The first time-controlled operation in the product (Issue #107): triggers a run of {@link
 * SendErinnerungen} daily — nothing else. Like a presenter, this trigger calls exclusively the use
 * case port, never the service directly.
 *
 * <p>Deliberately without a button for the Organizer (`ABDECKUNG.md` line 292): whoever prepared
 * the Sprechtag three weeks ahead is exactly the one who has other things to do on the day before.
 * The time of day is configurable ({@code elternsprechtag.scheduler.erinnerung-cron}), so that it
 * can be moved without a deployment in case it clashes with the SMTP window or other runs.
 */
@Component
@RequiredArgsConstructor
@Slf4j
class ErinnerungScheduler {

  private final SendErinnerungen sendErinnerungen;

  @Scheduled(cron = "${elternsprechtag.scheduler.erinnerung-cron}")
  void run() {
    int count = sendErinnerungen.sendErinnerungen();
    log.info("Erinnerung run: {} Buchung(en) reminded", count);
  }
}
