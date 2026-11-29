package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.BuchungRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.LehrkraftPlan;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Die Namenssuche der Auswertung (Issue #121) — der Weg drumherum für die bewusst fehlende
 * Elternsicht: Ruft eine Familie an und fragt nach ihrem Termin, findet der Organizer sie über den
 * Namen.
 *
 * <p>Der Begriff zerfällt in Wörter; eine Zeile passt, wenn <em>jedes</em> Wort als Teilstring im
 * Schüler- oder Elternnamen vorkommt, ohne Unterschied zwischen Groß- und Kleinschreibung. So findet
 * „Lena Müller" auch „Müller, Lena" — das Namensfeld schreibt keine Reihenfolge vor. Umlaute werden
 * bewusst nicht angeglichen.
 *
 * <p>Bewusst <b>Vaadin-frei</b> und ohne Zustand, damit die Regel ohne UI unit-testbar ist. Den
 * Begriff hält die View, die Entscheidungen für die Anzeige trifft der {@link AuswertungPresenter}.
 */
final class NameSearch {

  private static final NameSearch NONE = new NameSearch("", List.of());

  private final String term;
  private final List<String> words;

  private NameSearch(String term, List<String> words) {
    this.term = term;
    this.words = words;
  }

  /** Die Suche zu einem eingegebenen Begriff; {@code null} oder nur Leerzeichen heißt: keine. */
  static NameSearch of(String input) {
    String term = input == null ? "" : input.strip();
    if (term.isEmpty()) {
      return NONE;
    }
    return new NameSearch(
        term, Arrays.stream(term.split("\\s+")).map(NameSearch::normalized).toList());
  }

  /** Ob überhaupt gesucht wird — ohne Begriff bleibt jede Liste, wie sie ist. */
  boolean isActive() {
    return !words.isEmpty();
  }

  /** Der Begriff, wie er im Hinweis „Keine Buchung passt zu …" steht — ohne Randleerzeichen. */
  String term() {
    return term;
  }

  boolean matches(BuchungRow row) {
    // Ein Wort enthält kein Leerzeichen und kann deshalb nicht über die Fuge zwischen beiden Namen
    // hinweg treffen.
    String names =
        normalized(Objects.toString(row.schuelerName(), "")
            + " "
            + Objects.toString(row.elternName(), ""));
    return words.stream().allMatch(names::contains);
  }

  /**
   * Die Pläne mit nur noch den passenden Zeilen — geltende wie stornierte. Ein Plan bleibt stehen,
   * solange er eine <em>sichtbare</em> passende Zeile hat; stornierte zählen dafür nur, wenn sie
   * angezeigt werden. Die Kopfzahlen ({@code count}, {@code entfallenCount}) bleiben unverändert:
   * Sie beschreiben die Auslastung der Lehrkraft, nicht die Trefferliste.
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

  /** Wie viele stornierte Buchungen in diesen Plänen passen — für den Hinweis bei ausgeblendeten. */
  int stornierteMatches(List<LehrkraftPlan> plans) {
    if (!isActive()) {
      return 0;
    }
    return (int) plans.stream().flatMap(plan -> plan.stornierte().stream()).filter(this::matches).count();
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
