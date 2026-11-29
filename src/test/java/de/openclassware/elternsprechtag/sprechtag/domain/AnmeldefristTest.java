package de.openclassware.elternsprechtag.sprechtag.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

/**
 * Der Wertebereich der Anmeldefrist (Issue #122): 0 bis 28 Tage vor dem Sprechtag. Die Obergrenze
 * fängt den Tippfehler ab — 40 statt 4 schlösse die Anmeldung wochenlang vorher.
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

  /** Dieselbe Grenze, an der die Formularvalidierung fragt, bevor der Konstruktor wirft. */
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

  /** Ab 1 zählt der letzte Tag ganz — der Schluss ist die Mitternacht danach. */
  @Test
  void fromOneDay_anmeldungClosesAtTheEndOfTheLastDay() {
    assertThat(Anmeldefrist.ofDays(4).anmeldeschlussFor(DATE, START))
        .isEqualTo(LocalDateTime.of(2026, 3, 21, 0, 0));
    assertThat(Anmeldefrist.ofDays(1).anmeldeschlussFor(DATE, START))
        .isEqualTo(DATE.atStartOfDay());
  }

  /** Issue #118 — bei 0 stünden sonst am Tag selbst Slots zur Wahl, die schon begonnen haben. */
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
