package de.openclassware.elternsprechtag.sprechtag.adapter.out.version;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion.Version;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Versions;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Component;

/**
 * Fulfills {@link Versions} from the build information that the Spring Boot Maven plugin writes
 * ({@code build-info}). Without a {@code revision} (local build, tests) it is a development build.
 * The version is determined once on creation: a contradictory build — revision but no build time —
 * stops the start instead of passing as a development build.
 */
@Component
class BuildInfoVersions implements Versions {

  private static final int SHORT_SHA = 7;
  private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");

  private final Version version;

  BuildInfoVersions(Optional<BuildProperties> buildProperties) {
    this.version = buildProperties.map(BuildInfoVersions::versionOf).orElseGet(BuildInfoVersions::developmentBuild);
  }

  @Override
  public Version current() {
    return version;
  }

  private static Version versionOf(BuildProperties properties) {
    String revision = properties.get("revision");
    if (revision == null || revision.isBlank()) {
      return developmentBuild();
    }
    if (properties.getTime() == null) {
      throw new IllegalStateException(
          "Build information has revision " + revision + " but no build time");
    }
    String sha = revision.strip();
    return new Version(
        false,
        sha.substring(0, Math.min(SHORT_SHA, sha.length())),
        properties.getTime().atZone(ZONE).toLocalDate());
  }

  private static Version developmentBuild() {
    return new Version(true, null, null);
  }
}
