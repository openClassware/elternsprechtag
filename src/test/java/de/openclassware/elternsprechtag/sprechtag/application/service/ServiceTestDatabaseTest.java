package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.SprechtagKontextTestConfig;
import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * Records against which database the service seam runs.
 *
 * <p>Without this test the difference is invisible: by default {@code @DataJdbcTest} substitutes an
 * embedded database ({@code Replace.NON_TEST}), and the suite stays green in doing so — only
 * against a different database than production. Exactly that should no longer happen:
 * database-specific behavior has to become visible in tests, and from Flyway on there is only one
 * truth about the schema.
 *
 * <p>If this test fails, the service seam runs against a substituted database again — then {@code
 * Replace.NONE} is missing at {@link ServiceTest}.
 *
 * <p>The {@code @Import} list is of no importance for the statement of the test and only there so
 * that the Spring context is the same as in the other service tests. Without it a cache key of its
 * own would result and the suite would start up a second context merely for this one assertion.
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
class ServiceTestDatabaseTest {

  @Autowired private DataSource dataSource;

  @Test
  void serviceTestsRunAgainstPostgres() throws SQLException {
    try (Connection connection = dataSource.getConnection()) {
      assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("PostgreSQL");
    }
  }
}
