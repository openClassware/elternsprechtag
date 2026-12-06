package de.openclassware.elternsprechtag.schulorganisation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.openclassware.elternsprechtag.SchulorganisationContextTestConfig;
import de.openclassware.elternsprechtag.SprechtagContextTestConfig;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten.LehrauftraegeReaktiviert;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrauftragItem;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.LehrauftragSuche;
import de.openclassware.elternsprechtag.schulorganisation.application.port.in.ViewStammdaten.Verdeckung;
import de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumNotFoundException;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * The Gesamtliste of the Lehraufträge and the Schuljahreswechsel on it: reading with search, filter
 * and the reason a Lehrauftrag is hidden, Stilllegen by selection, Reaktivieren with its conflicts.
 */
@ServiceTest
@Import({SprechtagContextTestConfig.class, SchulorganisationContextTestConfig.class})
class MaintainLehrauftraegeTest extends AbstractServiceTest {

  @Autowired private ViewStammdaten viewStammdaten;

  private UUID berg;
  private UUID klasse5a;
  private UUID deutsch;

  private void fixtures() {
    berg = persistLehrkraft("Anna", "Berg", "BER");
    klasse5a = persistKlasse("5a");
    deutsch = persistFach("Deutsch", "D");
  }

  private List<LehrauftragItem> list(String search, UUID klasse, UUID fach, boolean stillgelegt) {
    return viewStammdaten.lehrauftraege(new LehrauftragSuche(search, klasse, fach, stillgelegt));
  }

  private List<UUID> ids(List<LehrauftragItem> items) {
    return items.stream().map(LehrauftragItem::id).toList();
  }

  @Nested
  class DieGesamtliste {

    @Test
    void showsKlasseFachAndLehrkraftOfEachLehrauftrag() {
      fixtures();
      UUID id = persistLehrauftrag(berg, klasse5a, deutsch);

      assertThat(list("", null, null, false))
          .containsExactly(
              new LehrauftragItem(id, "5a", "Deutsch", "BER", "Anna", "Berg", false, List.of()));
    }

    @Test
    void isOrderedByKlasseThenFach() {
      fixtures();
      UUID klasse5b = persistKlasse("5b");
      UUID mathe = persistFach("Mathematik", "M");
      UUID a = persistLehrauftrag(berg, klasse5b, deutsch);
      UUID b = persistLehrauftrag(berg, klasse5a, mathe);
      UUID c = persistLehrauftrag(berg, klasse5a, deutsch);

      assertThat(ids(list("", null, null, false))).containsExactly(c, b, a);
    }

    @Test
    void searchMatchesKuerzelNameKlasseAndFach() {
      fixtures();
      UUID klasse7b = persistKlasse("7b");
      UUID mathe = persistFach("Mathematik", "Ma");
      UUID meier = persistLehrkraft("Paul", "Meier", "MEI");
      UUID a = persistLehrauftrag(berg, klasse5a, deutsch);
      UUID b = persistLehrauftrag(meier, klasse7b, mathe);

      assertThat(ids(list("ber", null, null, false))).containsExactly(a);
      assertThat(ids(list("anna", null, null, false))).containsExactly(a);
      assertThat(ids(list("Paul Meier", null, null, false))).containsExactly(b);
      assertThat(ids(list("7B", null, null, false))).containsExactly(b);
      assertThat(ids(list("mathe", null, null, false))).containsExactly(b);
      assertThat(ids(list("%", null, null, false))).isEmpty();
    }

    @Test
    void filtersByKlasseAndFach() {
      fixtures();
      UUID klasse5b = persistKlasse("5b");
      UUID mathe = persistFach("Mathematik", "M");
      UUID a = persistLehrauftrag(berg, klasse5a, deutsch);
      UUID b = persistLehrauftrag(berg, klasse5b, deutsch);
      UUID c = persistLehrauftrag(berg, klasse5a, mathe);

      assertThat(ids(list("", klasse5a, null, false))).containsExactlyInAnyOrder(a, c);
      assertThat(ids(list("", null, deutsch, false))).containsExactlyInAnyOrder(a, b);
      assertThat(ids(list("", klasse5a, deutsch, false))).containsExactly(a);
    }

    @Test
    void hidesStillgelegteLehrauftraegeByDefault() {
      fixtures();
      UUID id = persistLehrauftrag(berg, klasse5a, deutsch);
      maintainStammdaten.lehrauftragStilllegen(id);

      assertThat(list("", null, null, false)).isEmpty();
      assertThat(list("", null, null, true))
          .containsExactly(
              new LehrauftragItem(id, "5a", "Deutsch", "BER", "Anna", "Berg", true, List.of()));
    }

    @Test
    void marksAnActiveLehrauftragAsHiddenAndNamesTheReason() {
      fixtures();
      UUID id = persistLehrauftrag(berg, klasse5a, deutsch);

      maintainStammdaten.lehrkraftStilllegen(berg);
      assertThat(list("", null, null, false))
          .singleElement()
          .satisfies(
              item -> {
                assertThat(item.stillgelegt()).isFalse();
                assertThat(item.verdeckt()).isTrue();
                assertThat(item.verdeckungen()).containsExactly(Verdeckung.LEHRKRAFT);
              });

      maintainStammdaten.klasseStilllegen(klasse5a);
      maintainStammdaten.fachStilllegen(deutsch);
      assertThat(list("", null, null, false))
          .singleElement()
          .extracting(LehrauftragItem::verdeckungen)
          .isEqualTo(List.of(Verdeckung.LEHRKRAFT, Verdeckung.KLASSE, Verdeckung.FACH));
      assertThat(ids(list("", null, null, false))).containsExactly(id);
    }

    @Test
    void anActiveLehrauftragWithActiveBezuegeIsNotHidden() {
      fixtures();
      persistLehrauftrag(berg, klasse5a, deutsch);

      assertThat(list("", null, null, false))
          .singleElement()
          .satisfies(item -> assertThat(item.verdeckt()).isFalse());
    }
  }

  @Nested
  class DasStilllegen {

    @Test
    void stilllegtSeveralAtOnce() {
      fixtures();
      UUID klasse5b = persistKlasse("5b");
      UUID a = persistLehrauftrag(berg, klasse5a, deutsch);
      UUID b = persistLehrauftrag(berg, klasse5b, deutsch);
      UUID c = persistLehrauftrag(berg, persistKlasse("5c"), deutsch);

      maintainStammdaten.lehrauftraegeStilllegen(List.of(a, b));

      assertThat(ids(list("", null, null, false))).containsExactly(c);
    }

    @Test
    void isAllOrNothing() {
      fixtures();
      UUID a = persistLehrauftrag(berg, klasse5a, deutsch);

      assertThatThrownBy(
              () -> maintainStammdaten.lehrauftraegeStilllegen(List.of(a, UUID.randomUUID())))
          .isInstanceOf(StammdatumNotFoundException.class);

      assertThat(ids(list("", null, null, false))).containsExactly(a);
    }
  }

  @Nested
  class DasReaktivieren {

    @Test
    void bringsTheSameLehrauftragBack() {
      fixtures();
      UUID id = persistLehrauftrag(berg, klasse5a, deutsch);
      maintainStammdaten.lehrauftragStilllegen(id);

      LehrauftraegeReaktiviert result = maintainStammdaten.lehrauftraegeReaktivieren(List.of(id));

      assertThat(result).isEqualTo(new LehrauftraegeReaktiviert(1, 0, 0));
      assertThat(ids(list("", null, null, false))).containsExactly(id);
    }

    @Test
    void ofAnActiveLehrauftragChangesNothingAndIsNoConflict() {
      fixtures();
      UUID id = persistLehrauftrag(berg, klasse5a, deutsch);

      LehrauftraegeReaktiviert result =
          maintainStammdaten.lehrauftraegeReaktivieren(List.of(id, id));

      assertThat(result).isEqualTo(new LehrauftraegeReaktiviert(0, 0, 0));
      assertThat(ids(list("", null, null, false))).containsExactly(id);
    }

    @Test
    void isRefusedWhileABezugIsStillgelegt() {
      fixtures();
      UUID id = persistLehrauftrag(berg, klasse5a, deutsch);
      maintainStammdaten.lehrauftragStilllegen(id);
      maintainStammdaten.klasseStilllegen(klasse5a);

      LehrauftraegeReaktiviert result = maintainStammdaten.lehrauftraegeReaktivieren(List.of(id));

      assertThat(result).isEqualTo(new LehrauftraegeReaktiviert(0, 1, 0));
      assertThat(result.konflikte()).isEqualTo(1);
      assertThat(list("", null, null, false)).isEmpty();
    }

    @Test
    void isRefusedForEachStillgelegtBezug() {
      fixtures();
      UUID a = persistLehrauftrag(berg, klasse5a, deutsch);
      UUID b = persistLehrauftrag(persistLehrkraft("Paul", "Meier", "MEI"), klasse5a, deutsch);
      UUID c = persistLehrauftrag(berg, persistKlasse("5b"), deutsch);
      maintainStammdaten.lehrauftraegeStilllegen(List.of(a, b, c));
      maintainStammdaten.fachStilllegen(deutsch);

      assertThat(maintainStammdaten.lehrauftraegeReaktivieren(List.of(a, b, c)))
          .isEqualTo(new LehrauftraegeReaktiviert(0, 3, 0));
    }

    @Test
    void isRefusedWhileTheTripleIsActiveAgain() {
      fixtures();
      UUID old = persistLehrauftrag(berg, klasse5a, deutsch);
      maintainStammdaten.lehrauftragStilllegen(old);
      UUID renewed = persistLehrauftrag(berg, klasse5a, deutsch);

      LehrauftraegeReaktiviert result = maintainStammdaten.lehrauftraegeReaktivieren(List.of(old));

      assertThat(result).isEqualTo(new LehrauftraegeReaktiviert(0, 0, 1));
      assertThat(ids(list("", null, null, false))).containsExactly(renewed);
    }

    @Test
    void ofTwoStillgelegteWithTheSameTripleBringsOnlyOneBack() {
      fixtures();
      UUID first = persistLehrauftrag(berg, klasse5a, deutsch);
      maintainStammdaten.lehrauftragStilllegen(first);
      UUID second = persistLehrauftrag(berg, klasse5a, deutsch);
      maintainStammdaten.lehrauftragStilllegen(second);

      LehrauftraegeReaktiviert result =
          maintainStammdaten.lehrauftraegeReaktivieren(List.of(first, second));

      assertThat(result).isEqualTo(new LehrauftraegeReaktiviert(1, 0, 1));
      assertThat(list("", null, null, false)).hasSize(1);
    }

    @Test
    void reportsTheConflictsAndBringsBackTheRest() {
      fixtures();
      UUID klasse5b = persistKlasse("5b");
      UUID ok = persistLehrauftrag(berg, klasse5a, deutsch);
      UUID blocked = persistLehrauftrag(berg, klasse5b, deutsch);
      maintainStammdaten.lehrauftraegeStilllegen(List.of(ok, blocked));
      maintainStammdaten.klasseStilllegen(klasse5b);

      LehrauftraegeReaktiviert result =
          maintainStammdaten.lehrauftraegeReaktivieren(List.of(ok, blocked));

      assertThat(result).isEqualTo(new LehrauftraegeReaktiviert(1, 1, 0));
      assertThat(ids(list("", null, null, false))).containsExactly(ok);
    }

    @Test
    void ofAnUnknownLehrauftragFails() {
      assertThatThrownBy(
              () -> maintainStammdaten.lehrauftraegeReaktivieren(List.of(UUID.randomUUID())))
          .isInstanceOf(StammdatumNotFoundException.class);
    }
  }
}
