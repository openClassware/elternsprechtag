package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.EmailRepetition.Match;
import org.junit.jupiter.api.Test;

/**
 * Unit-Tests der Vaadin-freien Regel für die zweite E-Mail-Eingabe (Issue #111): Randleerzeichen
 * und Groß-/Kleinschreibung zählen nicht, ein echter Dreher schon.
 */
class EmailRepetitionTest {

  @Test
  void withoutRepetition_isEmpty() {
    for (String repetition : new String[] {null, "", "   "}) {
      assertThat(EmailRepetition.compare("anna@example.com", repetition))
          .isEqualTo(Match.EMPTY);
    }
  }

  @Test
  void identicalInputs_areEqual() {
    assertThat(EmailRepetition.compare("anna@example.com", "anna@example.com"))
        .isEqualTo(Match.EQUAL);
  }

  @Test
  void surroundingSpaces_doNotCount() {
    assertThat(EmailRepetition.compare(" anna@example.com", "anna@example.com  "))
        .isEqualTo(Match.EQUAL);
  }

  @Test
  void upperAndLowerCase_doNotCount() {
    assertThat(EmailRepetition.compare("Anna@Example.com", "anna@EXAMPLE.COM"))
        .isEqualTo(Match.EQUAL);
  }

  @Test
  void transposedLetters_areDifferent() {
    assertThat(EmailRepetition.compare("anna@example.com", "anan@example.com"))
        .isEqualTo(Match.DIFFERENT);
  }

  @Test
  void repetitionWithoutFirstInput_isDifferent() {
    assertThat(EmailRepetition.compare(null, "anna@example.com"))
        .isEqualTo(Match.DIFFERENT);
    assertThat(EmailRepetition.compare("", "anna@example.com"))
        .isEqualTo(Match.DIFFERENT);
  }
}
