package de.openclassware.elternsprechtag.sprechtag.adapter.in.scheduler;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Anonymisieren;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Triggers an Anonymisierung run through {@link Anonymisieren} at night (Issue #126) — nothing
 * else. The time of day is configurable on its own ({@code
 * elternsprechtag.scheduler.anonymisierung-cron}) and deliberately separate from {@link
 * AbschlussScheduler} and {@link ErinnerungScheduler}: a failure of the one run leaves the others
 * standing.
 */
@Component
@RequiredArgsConstructor
@Slf4j
class AnonymisierungScheduler {

  private final Anonymisieren anonymisieren;

  @Scheduled(cron = "${elternsprechtag.scheduler.anonymisierung-cron}")
  void run() {
    int count = anonymisieren.anonymisieren();
    log.info("Anonymisierung run: {} Sprechtag(e) anonymisiert", count);
  }
}
