package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * The daily Abschluss run (Issue #124) against a real database: candidates come from the query
 * port, the decision is made at the {@code Sprechtag} aggregate. The edge cases of the rule — end
 * time on the same day, final states — stand without Spring in {@code SprechtagTest}.
 */
@ServiceTest
@Import(SprechtagContextTestConfig.class)
class AbschliessenTest extends AbstractServiceTest {

  private Sprechtag sprechtag(LocalDate date, SprechtagStatus status) {
    return persistSprechtag(
        "Frühling",
        date,
        LocalTime.of(14, 0),
        LocalTime.of(15, 0),
        15,
        status,
        persistKlasse("5a-" + date + "-" + status));
  }

  @Test
  void abschliessenAllPast_setsThePastSprechtagAbgeschlossenAndCountsIt() {
    Sprechtag yesterday = sprechtag(LocalDate.now().minusDays(1), SprechtagStatus.VEROEFFENTLICHT);

    int count = abschliessen.abschliessenAllPast();

    assertThat(count).isEqualTo(1);
    assertThat(loadSprechtag(yesterday.id().value()).status())
        .isEqualTo(SprechtagStatus.ABGESCHLOSSEN);
  }

  @Test
  void abschliessenAllPast_leavesFutureAndAbgesagteSprechtageUntouched() {
    Sprechtag tomorrow = sprechtag(LocalDate.now().plusDays(1), SprechtagStatus.VEROEFFENTLICHT);
    Sprechtag abgesagt = sprechtag(LocalDate.now().minusDays(1), SprechtagStatus.ABGESAGT);

    int count = abschliessen.abschliessenAllPast();

    assertThat(count).isZero();
    assertThat(loadSprechtag(tomorrow.id().value()).status())
        .isEqualTo(SprechtagStatus.VEROEFFENTLICHT);
    assertThat(loadSprechtag(abgesagt.id().value()).status()).isEqualTo(SprechtagStatus.ABGESAGT);
  }
}
