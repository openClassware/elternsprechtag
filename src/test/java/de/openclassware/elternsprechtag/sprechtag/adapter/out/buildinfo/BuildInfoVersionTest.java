package de.openclassware.elternsprechtag.sprechtag.adapter.out.buildinfo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewVersion.Version;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.info.BuildProperties;

/** The build-information adapter without Spring and without a database. */
class BuildInfoVersionTest {

  private static BuildProperties build(String revision, String time) {
    Properties entries = new Properties();
    if (revision != null) {
      entries.setProperty("revision", revision);
    }
    if (time != null) {
      entries.setProperty("time", time);
    }
    return new BuildProperties(entries);
  }

  private static Version versionOf(BuildProperties properties) {
    return new BuildInfoVersion(Optional.ofNullable(properties)).current();
  }

  @Test
  void official_build_yields_short_revision_and_build_date() {
    Version version =
        versionOf(build("a1b2c3d4e5f60718293a4b5c6d7e8f9012345678", "2026-12-05T10:15:30Z"));

    assertThat(version).isEqualTo(new Version(false, "a1b2c3d", LocalDate.of(2026, 12, 5)));
  }

  @Test
  void short_revision_stays_as_is() {
    assertThat(versionOf(build("abc12", "2026-12-05T10:15:30Z")).revision()).isEqualTo("abc12");
  }

  @Test
  void without_build_information_it_is_a_development_build() {
    assertThat(versionOf(null)).isEqualTo(Version.ofDevelopment());
  }

  @Test
  void empty_revision_is_a_development_build() {
    assertThat(versionOf(build("", "2026-12-05T10:15:30Z"))).isEqualTo(Version.ofDevelopment());
  }

  @Test
  void missing_revision_is_a_development_build() {
    assertThat(versionOf(build(null, "2026-12-05T10:15:30Z"))).isEqualTo(Version.ofDevelopment());
  }

  @Test
  void revision_without_build_time_fails() {
    assertThatThrownBy(() -> versionOf(build("a1b2c3d4e5f6", null)))
        .isInstanceOf(IllegalStateException.class);
  }
}
