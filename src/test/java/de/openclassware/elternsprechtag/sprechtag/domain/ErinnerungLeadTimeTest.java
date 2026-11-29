package de.openclassware.elternsprechtag.sprechtag.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * The due rule of the Erinnerung scheduler (Issue #107): "lapse instead of catching up" — a missed
 * run does not catch up on the dispatch the next day.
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
    // Lapse instead of catching up: a missed run on the day before does not deliver the Erinnerung
    // belatedly on the morning of the Sprechtag.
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

  /** The options stay fixed (#106) — even if the form offers them as a number. */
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
