package de.openclassware.elternsprechtag.config;

import de.openclassware.elternsprechtag.layout.VersionSource;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the shared layout, which knows no context, to the use case that knows the version. */
@Configuration
class LayoutConfiguration {

  @Bean
  VersionSource versionSource(ViewVersion viewVersion) {
    return () -> {
      var version = viewVersion.current();
      return new VersionSource.Version(
          version.development(), version.revision(), version.builtOn());
    };
  }
}
