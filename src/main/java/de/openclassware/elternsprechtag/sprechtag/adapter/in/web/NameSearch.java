package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.BuchungRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.LehrkraftPlan;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * The name search of the Auswertung (Issue #121) — the way around the deliberately missing Eltern
 * view: if a Familie calls and asks for its Termin, the Organizer finds it by the name.
 *
 * <p>The term breaks down into words; a row matches if <em>every</em> word occurs as a substring in
 * the Schüler or Eltern name, ignoring upper and lower case. This way "Lena Müller" also finds
 * "Müller, Lena" — the name field prescribes no order. Umlauts are deliberately not folded.
 *
 * <p>Deliberately <b>Vaadin-free</b> and without state, so that the rule can be unit-tested without
 * UI. The term is held by the view, the decisions for the display are made by the {@link
 * AuswertungPresenter}.
 */
final class NameSearch {

  private static final NameSearch NONE = new NameSearch("", List.of());

  private final String term;
  private final List<String> words;

  private NameSearch(String term, List<String> words) {
    this.term = term;
    this.words = words;
  }

  /** The search for an entered term; {@code null} or only spaces means: none. */
  static NameSearch of(String input) {
    String term = input == null ? "" : input.strip();
    if (term.isEmpty()) {
      return NONE;
    }
    return new NameSearch(
        term, Arrays.stream(term.split("\\s+")).map(NameSearch::normalized).toList());
  }

  /** Whether there is a search at all — without a term every list stays as it is. */
  boolean isActive() {
    return !words.isEmpty();
  }

  /**
   * The term as it stands in the notice "Keine Buchung passt zu …" — without surrounding spaces.
   */
  String term() {
    return term;
  }

  boolean matches(BuchungRow row) {
    // A word contains no space and therefore cannot match across the joint between the two names.
    String names =
        normalized(Objects.toString(row.schuelerName(), "")
            + " "
            + Objects.toString(row.elternName(), ""));
    return words.stream().allMatch(names::contains);
  }

  /**
   * The plans with only the matching rows left — valid as well as stornierte ones. A plan stays as
   * long as it has a <em>visible</em> matching row; stornierte ones count for that only if they are
   * displayed. The head numbers ({@code count}, {@code entfallenCount}) stay unchanged: they
   * describe the utilization of the Lehrkraft, not the list of matches.
   */
  List<LehrkraftPlan> filter(List<LehrkraftPlan> plans, boolean stornierteVisible) {
    if (!isActive()) {
      return plans;
    }
    return plans.stream()
        .map(this::onlyMatches)
        .filter(
            plan ->
                !plan.rows().isEmpty() || (stornierteVisible && !plan.stornierte().isEmpty()))
        .toList();
  }

  /** How many stornierte Buchungen in these plans match — for the notice on hidden ones. */
  int stornierteMatches(List<LehrkraftPlan> plans) {
    if (!isActive()) {
      return 0;
    }
    return (int)
        plans.stream()
            .flatMap(plan -> plan.stornierte().stream())
            .filter(this::matches)
            .count();
  }

  private LehrkraftPlan onlyMatches(LehrkraftPlan plan) {
    return new LehrkraftPlan(
        plan.lehrkraftId(),
        plan.kuerzel(),
        plan.displayName(),
        plan.count(),
        plan.entfallenCount(),
        plan.rows().stream().filter(this::matches).toList(),
        plan.stornierte().stream().filter(this::matches).toList());
  }

  private static String normalized(String text) {
    return text.toLowerCase(Locale.GERMAN);
  }
}
