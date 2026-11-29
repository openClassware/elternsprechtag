package de.openclassware.elternsprechtag;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * The cross-check to {@link DemoSeedMigrationTest}: a school instance — that is every instance
 * without the profile {@code demo} — starts on an empty database and gets no demo data in doing so.
 *
 * <p>That does not happen by itself but hangs on {@code db/demo} belonging to the Flyway search
 * paths exclusively in {@code application-demo.properties}. If the seed slipped into the default
 * directory {@code db/migration}, the Eltern of a real school would find made-up Lehrkräfte in
 * their lists of Termine — and the demo test would stay green, unaffected by it.
 */
@SpringBootTest(properties = "spring.flyway.clean-disabled=false")
@ActiveProfiles("test")
@Import(FlywayCleanSetup.class)
class SchoolInstanceWithoutDemoSeedTest {

  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void freshlyMigratedSchoolInstanceIsEmpty() {
    assertThat(count("faecher")).isZero();
    assertThat(count("klassen")).isZero();
    assertThat(count("lehrer")).isZero();
    assertThat(count("lehrauftrag")).isZero();
  }

  private Integer count(String table) {
    return jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
  }
}
