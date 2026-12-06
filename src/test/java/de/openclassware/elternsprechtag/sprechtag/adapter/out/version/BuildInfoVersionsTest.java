package de.openclassware.elternsprechtag.sprechtag.adapter.out.version;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion.Version;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.info.BuildProperties;

/**
 * The version adapter without Spring and without a database: which {@link Version} comes out for
 * which build information, and that a contradictory build stops the start.
 */
class BuildInfoVersionsTest {

  private static final String SHA = "a1b2c3d4e5f60718293a4b5c6d7e8f9012345678";
  private static final String TIME = "2026-12-05T10:15:30Z";

  private static Optional<BuildProperties> buildInfo(String revision, String time) {
    Properties entries = new Properties();
    entries.setProperty("group", "de.openclassware");
    entries.setProperty("artifact", "elternsprechtag");
    entries.setProperty("version", "0.0.1-SNAPSHOT");
    if (revision != null) {
      entries.setProperty("revision", revision);
    }
    if (time != null) {
      entries.setProperty("time", time);
    }
    return Optional.of(new BuildProperties(entries));
  }

  @Test
  void officialBuildShowsShortShaAndBuildDate() {
    Version version = new BuildInfoVersions(buildInfo(SHA, TIME)).current();

    assertThat(version).isEqualTo(new Version(false, "a1b2c3d", LocalDate.of(2026, 12, 5)));
  }

  @Test
  void noBuildInformationIsDevelopmentBuild() {
    Version version = new BuildInfoVersions(Optional.empty()).current();

    assertThat(version).isEqualTo(new Version(true, null, null));
  }

  @Test
  void emptyRevisionIsDevelopmentBuild() {
    assertThat(new BuildInfoVersions(buildInfo("", TIME)).current().development()).isTrue();
  }

  @Test
  void missingRevisionIsDevelopmentBuild() {
    assertThat(new BuildInfoVersions(buildInfo(null, TIME)).current().development()).isTrue();
  }

  @Test
  void revisionWithoutBuildTimeStopsTheStart() {
    assertThatThrownBy(() -> new BuildInfoVersions(buildInfo(SHA, null)))
        .isInstanceOf(IllegalStateException.class);
  }
}
