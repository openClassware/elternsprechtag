package de.openclassware.elternsprechtag.sprechtag.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

/**
 * The value range of the Anmeldefrist (Issue #122): 0 to 28 days before the Sprechtag. The upper
 * limit catches the typing error — 40 instead of 4 would close the Anmeldung weeks too early.
 */
class AnmeldefristTest {

  private static final LocalDate DATE = LocalDate.of(2026, 3, 24);
  private static final LocalTime START = LocalTime.of(15, 0);

  @Test
  void onTheDayItself_isAllowed() {
    assertThat(Anmeldefrist.ofDays(0).daysBefore()).isZero();
  }

  @Test
  void fourWeeksBefore_isAllowed() {
    assertThat(Anmeldefrist.ofDays(28).daysBefore()).isEqualTo(28);
  }

  @Test
  void afterTheSprechtag_doesNotExist() {
    assertThatThrownBy(() -> Anmeldefrist.ofDays(-1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void moreThanFourWeeksBefore_doesNotExist() {
    assertThatThrownBy(() -> Anmeldefrist.ofDays(29))
        .isInstanceOf(IllegalArgumentException.class);
  }

  /** The same limit the form validation asks at before the constructor throws. */
  @Test
  void isAllowed_followsTheConstructor() {
    assertThat(Anmeldefrist.isAllowed(0)).isTrue();
    assertThat(Anmeldefrist.isAllowed(28)).isTrue();
    assertThat(Anmeldefrist.isAllowed(-1)).isFalse();
    assertThat(Anmeldefrist.isAllowed(29)).isFalse();
  }

  @Test
  void defaultIsTheDayBefore() {
    assertThat(Anmeldefrist.DEFAULT.daysBefore()).isEqualTo(1);
  }

  @Test
  void lastDayIsTheDateMinusTheDays() {
    assertThat(Anmeldefrist.ofDays(4).lastDayFor(DATE)).isEqualTo(LocalDate.of(2026, 3, 20));
  }

  /** From 1 on, the last day counts in full — the Anmeldeschluss is the midnight after it. */
  @Test
  void fromOneDay_anmeldungClosesAtTheEndOfTheLastDay() {
    assertThat(Anmeldefrist.ofDays(4).anmeldeschlussFor(DATE, START))
        .isEqualTo(LocalDateTime.of(2026, 3, 21, 0, 0));
    assertThat(Anmeldefrist.ofDays(1).anmeldeschlussFor(DATE, START))
        .isEqualTo(DATE.atStartOfDay());
  }

  /**
   * Issue #118 — at 0, Slots that have already started would otherwise be selectable on the day
   * itself.
   */
  @Test
  void atZero_anmeldungClosesAtTheStart() {
    assertThat(Anmeldefrist.ofDays(0).anmeldeschlussFor(DATE, START))
        .isEqualTo(DATE.atTime(START));
  }

  @Test
  void onlyAtZero_anmeldungClosesAtTheStart() {
    assertThat(Anmeldefrist.ofDays(0).closesAtStart()).isTrue();
    assertThat(Anmeldefrist.ofDays(1).closesAtStart()).isFalse();
  }
}
