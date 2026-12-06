package de.openclassware.elternsprechtag.schulorganisation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.SchulorganisationContextTestConfig;
import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten.LehrauftraegeErteilt;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.Stammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrkraftLehrauftrag;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.FachItem;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.KlasseItem;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrkraftItem;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException.Merkmal;
import de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumNotFoundException;
import de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumStillgelegtException;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import java.util.List;
import java.util.UUID;
import org.assertj.core.groups.Tuple;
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
  @Autowired private Stammdaten stammdaten;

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

  @Nested
  class Faecher {

    private List<String> kuerzel(String search, boolean includeStillgelegt) {
      return viewStammdaten.faecher(search, includeStillgelegt).stream()
          .map(FachItem::kuerzel)
          .toList();
    }

    @Test
    void anlegenAndChangeShowUpInTheList() {
      UUID id = maintainStammdaten.createFach("Deutsch", "D");
      maintainStammdaten.updateFach(id, "Deutsch als Zweitsprache", "DaZ");

      assertThat(viewStammdaten.faecher("", false))
          .containsExactly(new FachItem(id, "Deutsch als Zweitsprache", "DaZ", false));
    }

    @Test
    void aStillgelegtesFachCannotBeChanged() {
      UUID id = maintainStammdaten.createFach("Deutsch", "D");
      maintainStammdaten.fachStilllegen(id);

      assertThatThrownBy(() -> maintainStammdaten.updateFach(id, "Englisch", "E"))
          .isInstanceOf(StammdatumStillgelegtException.class);
    }

    @Test
    void changingAnUnknownFachFails() {
      assertThatThrownBy(() -> maintainStammdaten.updateFach(UUID.randomUUID(), "Englisch", "E"))
          .isInstanceOf(StammdatumNotFoundException.class);
    }

    @Test
    void nameIsUniqueAmongTheActiveIgnoringCase() {
      maintainStammdaten.createFach("Deutsch", "D");

      assertThatThrownBy(() -> maintainStammdaten.createFach("DEUTSCH", "X"))
          .isInstanceOfSatisfying(
              DuplicateStammdatumException.class,
              e -> assertThat(e.merkmal()).isEqualTo(Merkmal.FACH_NAME));
    }

    @Test
    void kuerzelIsUniqueAmongTheActiveIgnoringCase() {
      maintainStammdaten.createFach("Deutsch", "D");

      assertThatThrownBy(() -> maintainStammdaten.createFach("Dänisch", "d"))
          .isInstanceOfSatisfying(
              DuplicateStammdatumException.class,
              e -> assertThat(e.merkmal()).isEqualTo(Merkmal.FACH_KUERZEL));
    }

    @Test
    void changingToTheKuerzelOfAnActiveFachFails() {
      maintainStammdaten.createFach("Deutsch", "D");
      UUID other = maintainStammdaten.createFach("Englisch", "E");

      assertThatThrownBy(() -> maintainStammdaten.updateFach(other, "Englisch", "D"))
          .isInstanceOf(DuplicateStammdatumException.class);
    }

    @Test
    void nameAndKuerzelCanBeTakenAgainAfterStilllegen() {
      UUID old = maintainStammdaten.createFach("Deutsch", "D");
      maintainStammdaten.fachStilllegen(old);

      maintainStammdaten.createFach("Deutsch", "D");

      assertThat(kuerzel("", false)).containsExactly("D");
    }

    @Test
    void stilllegenMakesTheFachDisappearFromTheDefaultList() {
      UUID id = maintainStammdaten.createFach("Deutsch", "D");

      maintainStammdaten.fachStilllegen(id);

      assertThat(kuerzel("", false)).isEmpty();
      assertThat(viewStammdaten.faecher("", true))
          .containsExactly(new FachItem(id, "Deutsch", "D", true));
    }

    @Test
    void stilllegenSeveralAtOnce() {
      UUID a = maintainStammdaten.createFach("Deutsch", "D");
      UUID b = maintainStammdaten.createFach("Englisch", "E");
      maintainStammdaten.createFach("Mathematik", "M");

      maintainStammdaten.faecherStilllegen(List.of(a, b));

      assertThat(kuerzel("", false)).containsExactly("M");
    }

    @Test
    void stilllegenSeveralIsAllOrNothing() {
      UUID a = maintainStammdaten.createFach("Deutsch", "D");

      assertThatThrownBy(
              () -> maintainStammdaten.faecherStilllegen(List.of(a, UUID.randomUUID())))
          .isInstanceOf(StammdatumNotFoundException.class);

      assertThat(kuerzel("", false)).containsExactly("D");
    }

    @Test
    void reaktivierenBringsTheSameFachBack() {
      UUID id = maintainStammdaten.createFach("Deutsch", "D");
      maintainStammdaten.fachStilllegen(id);

      maintainStammdaten.fachReaktivieren(id);
      maintainStammdaten.fachReaktivieren(id);

      assertThat(viewStammdaten.faecher("", false))
          .containsExactly(new FachItem(id, "Deutsch", "D", false));
    }

    @Test
    void reaktivierenFailsWhileAnActiveFachHasTheName() {
      UUID old = maintainStammdaten.createFach("Deutsch", "D");
      maintainStammdaten.fachStilllegen(old);
      maintainStammdaten.createFach("deutsch", "X");

      assertThatThrownBy(() -> maintainStammdaten.fachReaktivieren(old))
          .isInstanceOfSatisfying(
              DuplicateStammdatumException.class,
              e -> assertThat(e.merkmal()).isEqualTo(Merkmal.FACH_NAME));
    }

    @Test
    void reaktivierenFailsWhileAnActiveFachHasTheKuerzel() {
      UUID old = maintainStammdaten.createFach("Englisch", "E");
      maintainStammdaten.fachStilllegen(old);
      maintainStammdaten.createFach("English", "e");

      assertThatThrownBy(() -> maintainStammdaten.fachReaktivieren(old))
          .isInstanceOfSatisfying(
              DuplicateStammdatumException.class,
              e -> assertThat(e.merkmal()).isEqualTo(Merkmal.FACH_KUERZEL));
    }

    @Test
    void searchMatchesNameAndKuerzelIgnoringCase() {
      maintainStammdaten.createFach("Deutsch", "D");
      maintainStammdaten.createFach("Mathematik", "M");
      maintainStammdaten.createFach("Geschichte", "Gesch");
      maintainStammdaten.createFach("Kunst", "KU");

      assertThat(kuerzel("MATH", false)).containsExactly("M");
      assertThat(kuerzel("ku", false)).containsExactly("KU");
      assertThat(kuerzel("%", false)).isEmpty();
    }

    @Test
    void stilllegenKeepsTheLehrauftraegeButHidesThemFromTheOffer() {
      UUID klasse = persistKlasse("5a");
      UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
      UUID fach = persistFach("Deutsch", "D");
      UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, fach);
      assertThat(stammdaten.lehrauftraegeByKlasse(klasse)).hasSize(1);

      maintainStammdaten.fachStilllegen(fach);

      assertThat(stammdaten.lehrauftraegeByKlasse(klasse)).isEmpty();
      assertThat(stammdaten.lehrauftrag(lehrauftrag)).isPresent();

      maintainStammdaten.fachReaktivieren(fach);

      assertThat(stammdaten.lehrauftraegeByKlasse(klasse))
          .extracting(Stammdaten.LehrauftragSnapshot::fach)
          .containsExactly("Deutsch");
    }
  }

  @Nested
  class Lehrkraefte {

    private List<String> kuerzel(String search, boolean includeStillgelegt) {
      return viewStammdaten.lehrkraefte(search, includeStillgelegt).stream()
          .map(LehrkraftItem::kuerzel)
          .toList();
    }

    @Test
    void anlegenAndChangeShowUpInTheList() {
      UUID id = maintainStammdaten.createLehrkraft("Anna", "Berg", "BER");
      maintainStammdaten.updateLehrkraft(id, "Anna", "Adler", "ADL");

      assertThat(viewStammdaten.lehrkraefte("", false))
          .containsExactly(new LehrkraftItem(id, "Anna", "Adler", "ADL", false));
      assertThat(viewStammdaten.lehrkraft(id))
          .contains(new LehrkraftItem(id, "Anna", "Adler", "ADL", false));
    }

    @Test
    void anUnknownLehrkraftHasNoDetail() {
      assertThat(viewStammdaten.lehrkraft(UUID.randomUUID())).isEmpty();
    }

    @Test
    void aStillgelegteLehrkraftCannotBeChanged() {
      UUID id = maintainStammdaten.createLehrkraft("Anna", "Berg", "BER");
      maintainStammdaten.lehrkraftStilllegen(id);

      assertThatThrownBy(() -> maintainStammdaten.updateLehrkraft(id, "Anna", "Adler", "ADL"))
          .isInstanceOf(StammdatumStillgelegtException.class);
    }

    @Test
    void kuerzelIsUniqueAmongTheActiveIgnoringCase() {
      maintainStammdaten.createLehrkraft("Anna", "Berg", "BER");

      assertThatThrownBy(() -> maintainStammdaten.createLehrkraft("Bernd", "Bauer", "ber"))
          .isInstanceOfSatisfying(
              DuplicateStammdatumException.class,
              e -> assertThat(e.merkmal()).isEqualTo(Merkmal.LEHRKRAFT_KUERZEL));
    }

    @Test
    void changingToTheKuerzelOfAnActiveLehrkraftFails() {
      maintainStammdaten.createLehrkraft("Anna", "Berg", "BER");
      UUID other = maintainStammdaten.createLehrkraft("Carl", "Adler", "ADL");

      assertThatThrownBy(() -> maintainStammdaten.updateLehrkraft(other, "Carl", "Adler", "BER"))
          .isInstanceOf(DuplicateStammdatumException.class);
    }

    @Test
    void kuerzelCanBeTakenAgainAfterStilllegen() {
      UUID old = maintainStammdaten.createLehrkraft("Anna", "Berg", "BER");
      maintainStammdaten.lehrkraftStilllegen(old);

      maintainStammdaten.createLehrkraft("Bernd", "Bauer", "BER");

      assertThat(kuerzel("", false)).containsExactly("BER");
    }

    @Test
    void stilllegenSeveralAtOnce() {
      UUID a = maintainStammdaten.createLehrkraft("Anna", "Berg", "BER");
      UUID b = maintainStammdaten.createLehrkraft("Carl", "Adler", "ADL");
      maintainStammdaten.createLehrkraft("Dora", "Cramer", "CRA");

      maintainStammdaten.lehrkraefteStilllegen(List.of(a, b));

      assertThat(kuerzel("", false)).containsExactly("CRA");
      assertThat(kuerzel("", true)).hasSize(3);
    }

    @Test
    void stilllegenSeveralIsAllOrNothing() {
      UUID a = maintainStammdaten.createLehrkraft("Anna", "Berg", "BER");

      assertThatThrownBy(
              () -> maintainStammdaten.lehrkraefteStilllegen(List.of(a, UUID.randomUUID())))
          .isInstanceOf(StammdatumNotFoundException.class);

      assertThat(kuerzel("", false)).containsExactly("BER");
    }

    @Test
    void reaktivierenBringsTheSameLehrkraftBack() {
      UUID id = maintainStammdaten.createLehrkraft("Anna", "Berg", "BER");
      maintainStammdaten.lehrkraftStilllegen(id);

      maintainStammdaten.lehrkraftReaktivieren(id);
      maintainStammdaten.lehrkraftReaktivieren(id);

      assertThat(viewStammdaten.lehrkraefte("", false))
          .containsExactly(new LehrkraftItem(id, "Anna", "Berg", "BER", false));
    }

    @Test
    void reaktivierenFailsWhileAnActiveLehrkraftHasTheKuerzel() {
      UUID old = maintainStammdaten.createLehrkraft("Anna", "Berg", "BER");
      maintainStammdaten.lehrkraftStilllegen(old);
      maintainStammdaten.createLehrkraft("Bernd", "Bauer", "ber");

      assertThatThrownBy(() -> maintainStammdaten.lehrkraftReaktivieren(old))
          .isInstanceOfSatisfying(
              DuplicateStammdatumException.class,
              e -> assertThat(e.merkmal()).isEqualTo(Merkmal.LEHRKRAFT_KUERZEL));
    }

    @Test
    void searchMatchesKuerzelFirstNameAndLastNameIgnoringCase() {
      maintainStammdaten.createLehrkraft("Anna", "Berg", "BER");
      maintainStammdaten.createLehrkraft("Carl", "Adler", "ADL");

      assertThat(kuerzel("ber", false)).containsExactly("BER");
      assertThat(kuerzel("CARL", false)).containsExactly("ADL");
      assertThat(kuerzel("adler", false)).containsExactly("ADL");
      assertThat(kuerzel("%", false)).isEmpty();
    }

    @Test
    void stilllegenKeepsTheLehrauftraegeButHidesThemFromTheOffer() {
      UUID klasse = persistKlasse("5a");
      UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
      UUID fach = persistFach("Deutsch", "D");
      UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, fach);
      assertThat(stammdaten.lehrauftraegeByKlasse(klasse)).hasSize(1);

      maintainStammdaten.lehrkraftStilllegen(lehrkraft);

      assertThat(stammdaten.lehrauftraegeByKlasse(klasse)).isEmpty();
      assertThat(stammdaten.lehrauftrag(lehrauftrag)).isPresent();

      maintainStammdaten.lehrkraftReaktivieren(lehrkraft);

      assertThat(stammdaten.lehrauftraegeByKlasse(klasse))
          .extracting(Stammdaten.LehrauftragSnapshot::lehrkraftId)
          .containsExactly(lehrkraft);
    }
  }

  @Nested
  class Lehrauftraege {

    @Test
    void erteilenInBulkCreatesOneLehrauftragPerKlasse() {
      UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
      UUID fach = persistFach("Deutsch", "D");
      UUID k5a = persistKlasse("5a");
      UUID k5b = persistKlasse("5b");

      LehrauftraegeErteilt result =
          maintainStammdaten.lehrauftraegeErteilen(lehrkraft, fach, List.of(k5a, k5b));

      assertThat(result).isEqualTo(new LehrauftraegeErteilt(2, 0));
      assertThat(viewStammdaten.lehrauftraegeOf(lehrkraft))
          .extracting(LehrkraftLehrauftrag::klasse)
          .containsExactly("5a", "5b");
    }

    @Test
    void erteilenInBulkSkipsTheActiveTriplesAndCountsBoth() {
      UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
      UUID fach = persistFach("Deutsch", "D");
      UUID k5a = persistKlasse("5a");
      UUID k5b = persistKlasse("5b");
      UUID k7c = persistKlasse("7c");
      persistLehrauftrag(lehrkraft, k5a, fach);

      LehrauftraegeErteilt result =
          maintainStammdaten.lehrauftraegeErteilen(lehrkraft, fach, List.of(k5a, k5b, k7c, k7c));

      assertThat(result).isEqualTo(new LehrauftraegeErteilt(2, 1));
      assertThat(viewStammdaten.lehrauftraegeOf(lehrkraft)).hasSize(3);
    }

    @Test
    void aStillgelegtLehrauftragDoesNotStandInTheWayOfErteilenAgain() {
      UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
      UUID fach = persistFach("Deutsch", "D");
      UUID klasse = persistKlasse("5a");
      UUID old = persistLehrauftrag(lehrkraft, klasse, fach);
      maintainStammdaten.lehrauftraegeStilllegen(List.of(old));

      LehrauftraegeErteilt result =
          maintainStammdaten.lehrauftraegeErteilen(lehrkraft, fach, List.of(klasse));

      assertThat(result).isEqualTo(new LehrauftraegeErteilt(1, 0));
    }

    @Test
    void erteilenOfAnActiveTripleIsAFachlicheException() {
      UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
      UUID fach = persistFach("Deutsch", "D");
      UUID klasse = persistKlasse("5a");
      persistLehrauftrag(lehrkraft, klasse, fach);

      assertThatThrownBy(() -> maintainStammdaten.lehrauftragErteilen(lehrkraft, klasse, fach))
          .isInstanceOfSatisfying(
              DuplicateStammdatumException.class,
              e -> assertThat(e.merkmal()).isEqualTo(Merkmal.LEHRAUFTRAG));
    }

    @Test
    void stilllegenInBulkIsAllOrNone() {
      UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
      UUID fach = persistFach("Deutsch", "D");
      UUID k5a = persistKlasse("5a");
      UUID k5b = persistKlasse("5b");
      UUID first = persistLehrauftrag(lehrkraft, k5a, fach);
      UUID second = persistLehrauftrag(lehrkraft, k5b, fach);

      assertThatThrownBy(
              () -> maintainStammdaten.lehrauftraegeStilllegen(List.of(first, UUID.randomUUID())))
          .isInstanceOf(StammdatumNotFoundException.class);
      assertThat(viewStammdaten.lehrauftraegeOf(lehrkraft)).hasSize(2);

      maintainStammdaten.lehrauftraegeStilllegen(List.of(first, second));

      assertThat(viewStammdaten.lehrauftraegeOf(lehrkraft)).isEmpty();
    }

    @Test
    void theListOfALehrkraftMarksTheLehrauftraegeHiddenByAStillgelegtKlasseOrFach() {
      UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
      UUID deutsch = persistFach("Deutsch", "D");
      UUID mathe = persistFach("Mathe", "M");
      UUID k5a = persistKlasse("5a");
      UUID k5b = persistKlasse("5b");
      persistLehrauftrag(lehrkraft, k5a, deutsch);
      persistLehrauftrag(lehrkraft, k5b, deutsch);
      persistLehrauftrag(lehrkraft, k5a, mathe);
      maintainStammdaten.klasseStilllegen(k5b);
      maintainStammdaten.fachStilllegen(mathe);

      assertThat(viewStammdaten.lehrauftraegeOf(lehrkraft))
          .extracting(
              LehrkraftLehrauftrag::fach,
              LehrkraftLehrauftrag::klasse,
              LehrkraftLehrauftrag::klasseStillgelegt,
              LehrkraftLehrauftrag::fachStillgelegt)
          .containsExactly(
              Tuple.tuple("Deutsch", "5a", false, false),
              Tuple.tuple("Deutsch", "5b", true, false),
              Tuple.tuple("Mathe", "5a", false, true));
    }

    @Test
    void aLehrauftragWithAStillgelegtBezugIsNotOffered() {
      UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
      UUID fach = persistFach("Deutsch", "D");
      UUID klasse = persistKlasse("5a");
      persistLehrauftrag(lehrkraft, klasse, fach);
      maintainStammdaten.klasseStilllegen(klasse);

      assertThat(stammdaten.lehrauftraegeByKlasse(klasse)).isEmpty();
      assertThat(viewStammdaten.lehrauftraegeOf(lehrkraft)).hasSize(1);
    }
  }
}
