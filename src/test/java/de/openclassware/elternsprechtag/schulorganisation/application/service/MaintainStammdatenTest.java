package de.openclassware.elternsprechtag.schulorganisation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.SchulorganisationContextTestConfig;
import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.KlasseItem;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException.Merkmal;
import de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumNotFoundException;
import de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumStillgelegtException;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * The write and the read side of the Stammdatenpflege against a real database — the seam the
 * Stammdatenpflege (and later an interface to a source system) docks onto.
 *
 * <p>Both context configurations are needed only because {@link AbstractServiceTest} brings the
 * fixtures of the Sprechtag along; the subject here is the Schulorganisation alone.
 */
@ServiceTest
@Import({SprechtagContextTestConfig.class, SchulorganisationContextTestConfig.class})
class MaintainStammdatenTest extends AbstractServiceTest {

  @Autowired private ViewStammdaten viewStammdaten;

  private List<String> names(String search, boolean includeStillgelegt) {
    return viewStammdaten.klassen(search, includeStillgelegt).stream()
        .map(KlasseItem::name)
        .toList();
  }

  @Nested
  class Klassen {

    @Test
    void anlegenAndRenameShowUpInTheList() {
      UUID id = maintainStammdaten.createKlasse("5a");
      maintainStammdaten.updateKlasse(id, "5b");

      assertThat(viewStammdaten.klassen("", false))
          .containsExactly(new KlasseItem(id, "5b", false));
    }

    @Test
    void aStillgelegteKlasseCannotBeRenamed() {
      UUID id = maintainStammdaten.createKlasse("5a");
      maintainStammdaten.klasseStilllegen(id);

      assertThatThrownBy(() -> maintainStammdaten.updateKlasse(id, "5b"))
          .isInstanceOf(StammdatumStillgelegtException.class);
    }

    @Test
    void renamingAnUnknownKlasseFails() {
      assertThatThrownBy(() -> maintainStammdaten.updateKlasse(UUID.randomUUID(), "5b"))
          .isInstanceOf(StammdatumNotFoundException.class);
    }

    @Test
    void nameIsUniqueAmongTheActiveIgnoringCase() {
      maintainStammdaten.createKlasse("5a");

      assertThatThrownBy(() -> maintainStammdaten.createKlasse("5A"))
          .isInstanceOfSatisfying(
              DuplicateStammdatumException.class,
              e -> assertThat(e.merkmal()).isEqualTo(Merkmal.KLASSE_NAME));
    }

    @Test
    void renamingToTheNameOfAnActiveKlasseFails() {
      maintainStammdaten.createKlasse("5a");
      UUID other = maintainStammdaten.createKlasse("5b");

      assertThatThrownBy(() -> maintainStammdaten.updateKlasse(other, "5A"))
          .isInstanceOf(DuplicateStammdatumException.class);
    }

    @Test
    void nameCanBeTakenAgainAfterStilllegen() {
      UUID old = maintainStammdaten.createKlasse("5a");
      maintainStammdaten.klasseStilllegen(old);

      maintainStammdaten.createKlasse("5a");

      assertThat(names("", false)).containsExactly("5a");
    }

    @Test
    void stilllegenMakesTheKlasseDisappearFromTheDefaultList() {
      UUID id = maintainStammdaten.createKlasse("5a");

      maintainStammdaten.klasseStilllegen(id);

      assertThat(names("", false)).isEmpty();
      assertThat(viewStammdaten.klassen("", true))
          .containsExactly(new KlasseItem(id, "5a", true));
    }

    @Test
    void stilllegenTwiceIsNoError() {
      UUID id = maintainStammdaten.createKlasse("5a");
      maintainStammdaten.klasseStilllegen(id);

      maintainStammdaten.klasseStilllegen(id);

      assertThat(names("", true)).containsExactly("5a");
    }

    @Test
    void stilllegenSeveralAtOnce() {
      UUID a = maintainStammdaten.createKlasse("5a");
      UUID b = maintainStammdaten.createKlasse("5b");
      maintainStammdaten.createKlasse("5c");

      maintainStammdaten.klassenStilllegen(List.of(a, b));

      assertThat(names("", false)).containsExactly("5c");
    }

    @Test
    void stilllegenSeveralIsAllOrNothing() {
      UUID a = maintainStammdaten.createKlasse("5a");

      assertThatThrownBy(() -> maintainStammdaten.klassenStilllegen(List.of(a, UUID.randomUUID())))
          .isInstanceOf(StammdatumNotFoundException.class);

      assertThat(names("", false)).containsExactly("5a");
    }

    @Test
    void reaktivierenBringsTheSameKlasseBack() {
      UUID id = maintainStammdaten.createKlasse("5a");
      maintainStammdaten.klasseStilllegen(id);

      maintainStammdaten.klasseReaktivieren(id);

      assertThat(viewStammdaten.klassen("", false))
          .containsExactly(new KlasseItem(id, "5a", false));
    }

    @Test
    void reaktivierenTwiceIsNoError() {
      UUID id = maintainStammdaten.createKlasse("5a");
      maintainStammdaten.klasseStilllegen(id);
      maintainStammdaten.klasseReaktivieren(id);

      maintainStammdaten.klasseReaktivieren(id);

      assertThat(names("", false)).containsExactly("5a");
    }

    @Test
    void reaktivierenFailsWhileAnActiveKlasseHasTheName() {
      UUID old = maintainStammdaten.createKlasse("5a");
      maintainStammdaten.klasseStilllegen(old);
      maintainStammdaten.createKlasse("5A");

      assertThatThrownBy(() -> maintainStammdaten.klasseReaktivieren(old))
          .isInstanceOfSatisfying(
              DuplicateStammdatumException.class,
              e -> assertThat(e.merkmal()).isEqualTo(Merkmal.KLASSE_NAME));
      assertThat(names("", true)).containsExactlyInAnyOrder("5A", "5a");
    }

    @Test
    void searchIgnoresCaseAndMatchesPartsOfTheName() {
      maintainStammdaten.createKlasse("5a");
      maintainStammdaten.createKlasse("10A");
      maintainStammdaten.createKlasse("7b");

      assertThat(names("a", false)).containsExactly("10A", "5a");
      assertThat(names("  10 ", false)).containsExactly("10A");
      assertThat(names("%", false)).isEmpty();
    }

    @Test
    void searchAndFilterCombine() {
      maintainStammdaten.createKlasse("5a");
      UUID stillgelegt = maintainStammdaten.createKlasse("5b");
      maintainStammdaten.klasseStilllegen(stillgelegt);
      maintainStammdaten.createKlasse("7c");

      assertThat(names("5", false)).containsExactly("5a");
      assertThat(names("5", true)).containsExactly("5a", "5b");
    }
  }
}
