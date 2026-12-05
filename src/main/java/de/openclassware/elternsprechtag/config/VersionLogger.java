package de.openclassware.elternsprechtag.config;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion.Version;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Writes the running version to the log once the application is up. */
@Slf4j
@Component
@RequiredArgsConstructor
class VersionLogger {

  private final ViewVersion viewVersion;

  @EventListener(ApplicationReadyEvent.class)
  void logVersion() {
    Version version = viewVersion.current();
    if (version.development()) {
      log.info("Elternsprechtag started: development build");
    } else {
      log.info(
          "Elternsprechtag started: version {}, built on {}", version.revision(), version.builtOn());
    }
  }
}
