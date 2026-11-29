package de.openclassware.elternsprechtag;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Rejects words the glossaries rule out ("Begriffe, die wir nicht benutzen") in type names, test
 * types included (ADR 0008).
 *
 * <p>Entries that are only wrong in a certain context are left out, because a name alone does not
 * show its context: "Elternsprechtag" is also the product name, "Zeitfenster" also the opening hours
 * of the Sprechtag, "Anmeldung" also the Organizer login. The remaining part of the language rule is
 * a matter of review.
 */
class ForbiddenWordsTest {

  private static final String BASE_PACKAGE = "de.openclassware.elternsprechtag.";

  /**
   * Both spellings at every word boundary, so that neither "Klassenlehrer" nor "ElternLink" slips
   * through, but no match across two camel-case words: "LinkUrsprung" is no "Kurs".
   */
  private static final Pattern FORBIDDEN_WORDS =
      Pattern.compile(
          String.join(
              "|",
              "[Ll]ehrer",
              "[Aa]dmin",
              "[Ss]ekretariat",
              "[Ee]inladungs[Cc]ode",
              "[Pp]asswort",
              "[Bb]elegt",
              "[Dd]eadline",
              "[Oo]rganizer[Bb]uchung",
              "[Ee]ltern[Ll]ink",
              "[Zz]eit[Ss]truktur",
              "[Mm]aterialisier",
              "[Kk]urs",
              "[Uu]nterricht"));

  /** Today's violations. Whoever renames one of these types removes its line; none is ever added. */
  private static final Set<String> EXCEPTIONS =
      Set.of(
          "sprechtag.adapter.Elternlink",
          "sprechtag.adapter.ElternlinkTest",
          "sprechtag.application.port.in.Materialisieren",
          "sprechtag.application.service.MaterialisierenService",
          "sprechtag.domain.SprechtagTest$Zeitstruktur",
          "sprechtag.domain.TerminBelegtException",
          "sprechtag.domain.ZeitstrukturEingefrorenException");

  @Test
  void typeNames_containNoForbiddenWord() {
    Set<String> violations =
        new ClassFileImporter()
            .importPackages("de.openclassware.elternsprechtag").stream()
                .filter(type -> containsForbiddenWord(type.getSimpleName()))
                .map(JavaClass::getName)
                .map(name -> name.substring(BASE_PACKAGE.length()))
                .collect(Collectors.toSet());

    assertThat(violations)
        .as("Types named with a forbidden word; must match the exceptions exactly")
        .containsExactlyInAnyOrderElementsOf(EXCEPTIONS);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "LehrerRepository",
        "Klassenlehrer",
        "AdminView",
        "SekretariatPresenter",
        "Einladungscode",
        "EinladungsCodeRow",
        "PasswortDialog",
        "TerminBelegtException",
        "UnbelegtFilter",
        "DeadlinePolicy",
        "OrganizerBuchung",
        "Organizerbuchung",
        "Elternlink",
        "ElternLinkTest",
        "ZeitstrukturEingefrorenException",
        "Materialisieren",
        "MaterialisierungService",
        "KursId",
        "Unterricht"
      })
  void nameWithForbiddenWord_isRejected(String typeName) {
    assertThat(containsForbiddenWord(typeName)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "ElternsprechtagView",
        "Zeitfenster",
        "Anmeldefrist",
        "BuchungsvorgangService",
        "Lehrkraft",
        "Lehrauftrag",
        "OrganizerPresenter",
        "LinkUrsprung"
      })
  void glossaryTermOrContextDependentWord_isAccepted(String typeName) {
    assertThat(containsForbiddenWord(typeName)).isFalse();
  }

  private static boolean containsForbiddenWord(String typeName) {
    return FORBIDDEN_WORDS.matcher(typeName).find();
  }
}
