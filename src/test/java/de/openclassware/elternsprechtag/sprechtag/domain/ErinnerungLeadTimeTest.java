package de.openclassware.elternsprechtag.sprechtag.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * Die Fälligkeitsregel des Erinnerungs-Schedulers (Issue #107): „verfallen statt nachholen" — ein
 * verpasster Lauf holt den Versand nicht am nächsten Tag nach.
 */
class ErinnerungLeadTimeTest {

  private static final LocalDate SPRECHTAG = LocalDate.of(2026, 7, 20);

  @Test
  void einTag_isDueExactlyOnTheDayBefore() {
    assertThat(ErinnerungLeadTime.EIN_TAG.isDueOn(SPRECHTAG, SPRECHTAG.minusDays(1)))
        .isTrue();
  }

  @Test
  void einTag_onTheSprechtagItself_isNoLongerDue() {
    // Verfallen statt nachholen: Ein verpasster Lauf am Vortag liefert die Erinnerung nicht
    // nachträglich am Sprechtagmorgen.
    assertThat(ErinnerungLeadTime.EIN_TAG.isDueOn(SPRECHTAG, SPRECHTAG)).isFalse();
  }

  @Test
  void einTag_twoDaysBefore_isNotYetDue() {
    assertThat(ErinnerungLeadTime.EIN_TAG.isDueOn(SPRECHTAG, SPRECHTAG.minusDays(2)))
        .isFalse();
  }

  @Test
  void dreiTage_isDueExactlyThreeDaysBefore() {
    assertThat(ErinnerungLeadTime.DREI_TAGE.isDueOn(SPRECHTAG, SPRECHTAG.minusDays(3)))
        .isTrue();
  }

  @Test
  void ofDays_findsTheOptionForEachDistance() {
    for (ErinnerungLeadTime leadTime : ErinnerungLeadTime.values()) {
      assertThat(ErinnerungLeadTime.ofDays(leadTime.daysBefore())).isEqualTo(leadTime);
    }
  }

  /** Die Optionen bleiben fest (#106) — auch wenn das Formular sie als Zahl anbietet. */
  @Test
  void ofDays_outsideTheOptions_doesNotExist() {
    assertThat(ErinnerungLeadTime.isAllowed(4)).isFalse();
    assertThat(ErinnerungLeadTime.isAllowed(-1)).isFalse();
    assertThatThrownBy(() -> ErinnerungLeadTime.ofDays(4))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void keine_isNeverDue() {
    for (int days = 0; days <= 3; days++) {
      assertThat(ErinnerungLeadTime.KEINE.isDueOn(SPRECHTAG, SPRECHTAG.minusDays(days)))
          .isFalse();
    }
  }
}
