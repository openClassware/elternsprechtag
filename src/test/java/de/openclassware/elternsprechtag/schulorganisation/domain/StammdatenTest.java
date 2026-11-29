package de.openclassware.elternsprechtag.schulorganisation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Die Regeln der vier Stammdaten-Aggregate — plain JUnit, ohne Spring und ohne Datenbank.
 *
 * <p>Vier Wurzeln in einer Testklasse, weil sie dieselben zwei Regeln tragen (Pflichtangaben,
 * stillgelegt ist endgültig) und getrennte Dateien nur dieselbe Prüfung viermal buchstabierten.
 * Was sich je Aggregat unterscheidet, steht in der jeweiligen {@code @Nested}-Klasse.
 */
class StammdatenTest {

  @Nested
  class ALehrkraft {

    @Test
    void requiresFirstNameLastNameAndKuerzel() {
      assertThatThrownBy(() -> Lehrkraft.create(" ", "Berg", "BER"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> Lehrkraft.create("Anna", null, "BER"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> Lehrkraft.create("Anna", "Berg", ""))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void isStoredTrimmed() {
      Lehrkraft lehrkraft = Lehrkraft.create("  Anna ", " Berg", " BER ");

      assertThat(lehrkraft.firstName()).isEqualTo("Anna");
      assertThat(lehrkraft.lastName()).isEqualTo("Berg");
      assertThat(lehrkraft.kuerzel()).isEqualTo("BER");
    }

    @Test
    void isDisplayedAsFirstNameThenLastName() {
      assertThat(Lehrkraft.create("Anna", "Berg", "BER").displayName()).isEqualTo("Anna Berg");
    }

    @Test
    void canBeRenamed() {
      Lehrkraft lehrkraft = Lehrkraft.create("Anna", "Berg", "BER");

      lehrkraft.rename("Anna", "Berg-Adler", "BEA");

      assertThat(lehrkraft.lastName()).isEqualTo("Berg-Adler");
      assertThat(lehrkraft.kuerzel()).isEqualTo("BEA");
    }

    @Test
    void noLongerChanges_whenStillgelegt() {
      Lehrkraft lehrkraft = Lehrkraft.create("Anna", "Berg", "BER");
      lehrkraft.stilllegen();

      assertThat(lehrkraft.isStillgelegt()).isTrue();
      assertThatThrownBy(() -> lehrkraft.rename("Anna", "Adler", "ADL"))
          .isInstanceOf(StammdatumStillgelegtException.class);
    }

    @Test
    void canBeStillgelegtTwice_withoutAnyEffect() {
      Lehrkraft lehrkraft = Lehrkraft.create("Anna", "Berg", "BER");

      lehrkraft.stilllegen();
      lehrkraft.stilllegen();

      assertThat(lehrkraft.isStillgelegt()).isTrue();
    }

    @Test
    void startsWithVersionZero_becauseItWasNeverSaved() {
      assertThat(Lehrkraft.create("Anna", "Berg", "BER").version()).isZero();
    }
  }

  @Nested
  class AKlasse {

    @Test
    void requiresAName() {
      assertThatThrownBy(() -> Klasse.create("  ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void canBeRenamed() {
      Klasse klasse = Klasse.create("5a");

      klasse.rename("6a");

      assertThat(klasse.name()).isEqualTo("6a");
    }

    @Test
    void noLongerChanges_whenStillgelegt() {
      Klasse klasse = Klasse.create("5a");
      klasse.stilllegen();

      assertThatThrownBy(() -> klasse.rename("6a"))
          .isInstanceOf(StammdatumStillgelegtException.class);
    }
  }

  @Nested
  class AFach {

    @Test
    void requiresNameAndKuerzel() {
      assertThatThrownBy(() -> Fach.create("", "D")).isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> Fach.create("Deutsch", " "))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void canBeRenamed() {
      Fach fach = Fach.create("Deutsch", "D");

      fach.rename("Deutsch als Zweitsprache", "DaZ");

      assertThat(fach.name()).isEqualTo("Deutsch als Zweitsprache");
      assertThat(fach.kuerzel()).isEqualTo("DaZ");
    }

    @Test
    void noLongerChanges_whenStillgelegt() {
      Fach fach = Fach.create("Deutsch", "D");
      fach.stilllegen();

      assertThatThrownBy(() -> fach.rename("Englisch", "E"))
          .isInstanceOf(StammdatumStillgelegtException.class);
    }
  }

  @Nested
  class ALehrauftrag {

    private final LehrkraftId lehrkraft = LehrkraftId.generate();
    private final KlasseId klasse = KlasseId.generate();
    private final FachId fach = FachId.generate();

    @Test
    void refersToLehrkraftKlasseAndFach() {
      Lehrauftrag auftrag = Lehrauftrag.erteilen(lehrkraft, klasse, fach);

      assertThat(auftrag.lehrkraft()).isEqualTo(lehrkraft);
      assertThat(auftrag.klasse()).isEqualTo(klasse);
      assertThat(auftrag.fach()).isEqualTo(fach);
    }

    @Test
    void requiresAllThreeReferences() {
      assertThatThrownBy(() -> Lehrauftrag.erteilen(null, klasse, fach))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> Lehrauftrag.erteilen(lehrkraft, null, fach))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> Lehrauftrag.erteilen(lehrkraft, klasse, null))
          .isInstanceOf(NullPointerException.class);
    }

    /**
     * Die Eindeutigkeit je (Lehrkraft, Klasse, Fach) ist ausdrücklich <b>keine</b> Invariante dieses
     * Aggregats: Sie spannt über alle Lehraufträge, und ein Aggregat, das sie prüfen wollte, müsste
     * dafür alle laden. Sie steht als Constraint in der Datenbank (Issue #140).
     */
    @Test
    void doesNotKnowTheUniqueness() {
      Lehrauftrag one = Lehrauftrag.erteilen(lehrkraft, klasse, fach);
      Lehrauftrag sameContent = Lehrauftrag.erteilen(lehrkraft, klasse, fach);

      assertThat(sameContent.id()).isNotEqualTo(one.id());
    }

    @Test
    void canBeStillgelegt() {
      Lehrauftrag auftrag = Lehrauftrag.erteilen(lehrkraft, klasse, fach);

      auftrag.stilllegen();

      assertThat(auftrag.isStillgelegt()).isTrue();
    }
  }

  @Nested
  class AReconstitutedLehrkraft {

    @Test
    void keepsIdAndVersionUnchanged() {
      UUID id = UUID.randomUUID();

      Lehrkraft lehrkraft =
          Lehrkraft.reconstitute(LehrkraftId.of(id), 7L, "Anna", "Berg", "BER", false);

      assertThat(lehrkraft.id().value()).isEqualTo(id);
      assertThat(lehrkraft.version()).isEqualTo(7L);
    }

    /** Rekonstruieren prüft keine Übergänge — sonst käme ein stillgelegter Datensatz nie zurück. */
    @Test
    void alsoComesBackStillgelegt() {
      Lehrkraft lehrkraft =
          Lehrkraft.reconstitute(LehrkraftId.generate(), 3L, "Anna", "Berg", "BER", true);

      assertThat(lehrkraft.isStillgelegt()).isTrue();
    }
  }
}
