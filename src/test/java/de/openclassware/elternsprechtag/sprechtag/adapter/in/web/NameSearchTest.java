package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.BuchungRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.LehrkraftPlan;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests of the Vaadin-free name search of the Auswertung (Issue #121): splitting into words,
 * matches in Schüler or Eltern name, hidden plans without a match and the counting of stornierte
 * matches.
 */
class NameSearchTest {

  private static BuchungRow row(String schueler, String eltern) {
    return new BuchungRow(
        UUID.randomUUID(), LocalTime.of(16, 0), schueler, "5a", "Ma", eltern, null, false, false, null);
  }

  private static BuchungRow storniert(String schueler, String eltern) {
    return new BuchungRow(
        UUID.randomUUID(), LocalTime.of(16, 0), schueler, "5a", "Ma", eltern, null, true, false, null);
  }

  private static LehrkraftPlan plan(
      String name, List<BuchungRow> rows, List<BuchungRow> stornierte) {
    return new LehrkraftPlan(UUID.randomUUID(), "XY", name, rows.size(), 1, rows, stornierte);
  }

  @Test
  void withoutTerm_isInactiveAndKeepsEverything() {
    LehrkraftPlan empty = plan("Frau Leer", List.of(), List.of());
    List<LehrkraftPlan> plans = List.of(empty);

    for (String input : new String[] {null, "", "   "}) {
      NameSearch search = NameSearch.of(input);
      assertThat(search.isActive()).isFalse();
      assertThat(search.filter(plans, false)).isSameAs(plans);
      assertThat(search.stornierteMatches(plans)).isZero();
    }
  }

  @Test
  void term_isStripped() {
    assertThat(NameSearch.of("  Müller ").term()).isEqualTo("Müller");
  }

  @Test
  void substring_ignoringCase_inSchuelerOrElternName() {
    BuchungRow row = row("Lena Müller", "Sabine Schmidt");

    assertThat(NameSearch.of("mül").matches(row)).isTrue();
    assertThat(NameSearch.of("SCHMI").matches(row)).isTrue();
    assertThat(NameSearch.of("Meier").matches(row)).isFalse();
  }

  @Test
  void everyWordMustMatch_inAnyOrder() {
    BuchungRow row = row("Müller, Lena", "Sabine Müller");

    assertThat(NameSearch.of("Lena Müller").matches(row)).isTrue();
    assertThat(NameSearch.of("Lena   Sabine").matches(row)).isTrue();
    assertThat(NameSearch.of("Lena Meier").matches(row)).isFalse();
  }

  @Test
  void umlauts_areNotFolded() {
    assertThat(NameSearch.of("Muell").matches(row("Lena Müller", "Sabine Müller"))).isFalse();
  }

  @Test
  void filter_keepsOnlyMatchingRowsAndPlansWithMatch() {
    BuchungRow lena = row("Lena Müller", "Sabine Müller");
    BuchungRow tom = row("Tom Meier", "Kai Meier");
    LehrkraftPlan withMatch = plan("Frau A", List.of(lena, tom), List.of());
    LehrkraftPlan withoutMatch = plan("Herr B", List.of(tom), List.of());

    List<LehrkraftPlan> result =
        NameSearch.of("müller").filter(List.of(withMatch, withoutMatch), false);

    assertThat(result).singleElement().satisfies(plan -> {
      assertThat(plan.displayName()).isEqualTo("Frau A");
      assertThat(plan.rows()).containsExactly(lena);
      // The head numbers describe the Lehrkraft, not the matches.
      assertThat(plan.count()).isEqualTo(2);
      assertThat(plan.entfallenCount()).isEqualTo(1);
    });
  }

  @Test
  void stornierterMatch_keepsPlanOnlyWhenStornierteAreVisible() {
    BuchungRow old = storniert("Lena Müller", "Sabine Müller");
    LehrkraftPlan plan = plan("Frau A", List.of(row("Tom Meier", "Kai Meier")), List.of(old));
    NameSearch search = NameSearch.of("Müller");

    assertThat(search.filter(List.of(plan), false)).isEmpty();
    assertThat(search.filter(List.of(plan), true))
        .singleElement()
        .satisfies(p -> {
          assertThat(p.rows()).isEmpty();
          assertThat(p.stornierte()).containsExactly(old);
        });
  }

  @Test
  void stornierteMatches_countsAcrossAllPlans() {
    LehrkraftPlan a =
        plan("Frau A", List.of(), List.of(storniert("Lena Müller", "X"), storniert("Tom", "Y")));
    LehrkraftPlan b =
        plan("Herr B", List.of(row("Lena Müller", "X")), List.of(storniert("Z", "Müller")));

    assertThat(NameSearch.of("Müller").stornierteMatches(List.of(a, b))).isEqualTo(2);
  }
}
