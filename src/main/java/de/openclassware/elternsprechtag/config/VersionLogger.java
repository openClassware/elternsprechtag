package de.openclassware.elternsprechtag.config;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion.Version;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Writes the running version to the log once the application has started. */
@Slf4j
@RequiredArgsConstructor
@Component
class VersionLogger {

  private final ViewVersion viewVersion;

  @EventListener(ApplicationReadyEvent.class)
  void logVersion() {
    Version version = viewVersion.current();
    if (version.development()) {
      log.info("Elternsprechtag version: development build");
    } else {
      log.info(
          "Elternsprechtag version: {} (built on {})", version.revision(), version.builtOn());
    }
  }
}
