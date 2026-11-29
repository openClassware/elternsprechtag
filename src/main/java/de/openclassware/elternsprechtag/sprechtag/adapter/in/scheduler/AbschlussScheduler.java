package de.openclassware.elternsprechtag.sprechtag.adapter.in.scheduler;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Abschliessen;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Triggers an Abschluss run through {@link Abschliessen} at night (Issue #124) — nothing else.
 *
 * <p>A deletion period that hangs on a forgotten manual step is no period (`ABDECKUNG.md` line
 * 431): that the Sprechtag is over is established by the machine. The time of day is configurable
 * on its own ({@code elternsprechtag.scheduler.abschluss-cron}) and deliberately separate from the
 * {@link ErinnerungScheduler}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
class AbschlussScheduler {

  private final Abschliessen abschliessen;

  @Scheduled(cron = "${elternsprechtag.scheduler.abschluss-cron}")
  void run() {
    int count = abschliessen.abschliessenAllPast();
    log.info("Abschluss run: {} Sprechtag(e) abgeschlossen", count);
  }
}
