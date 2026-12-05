package de.openclassware.elternsprechtag.sprechtag.adapter.out.buildinfo;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion.Version;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.InstalledVersion;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Component;

/**
 * Fulfills {@link InstalledVersion} from the optional {@link BuildProperties} of the Maven build.
 *
 * <p>The version is determined once at construction: a contradictory build (revision without build
 * time) must stop the start instead of passing silently as a development build.
 */
@Component
class BuildInfoVersion implements InstalledVersion {

  private static final int SHORT_REVISION_LENGTH = 7;

  private final Version version;

  BuildInfoVersion(Optional<BuildProperties> buildProperties) {
    this.version = buildProperties.map(BuildInfoVersion::resolve).orElseGet(Version::ofDevelopment);
  }

  private static Version resolve(BuildProperties properties) {
    String revision = properties.get("revision");
    if (revision == null || revision.isBlank()) {
      return Version.ofDevelopment();
    }
    Instant time = properties.getTime();
    if (time == null) {
      throw new IllegalStateException(
          "Build information has revision " + revision + " but no build time");
    }
    String shortRevision =
        revision.length() > SHORT_REVISION_LENGTH
            ? revision.substring(0, SHORT_REVISION_LENGTH)
            : revision;
    return new Version(false, shortRevision, LocalDate.ofInstant(time, ZoneOffset.UTC));
  }

  @Override
  public Version current() {
    return version;
  }
}
