package de.openclassware.elternsprechtag.schulorganisation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * The rules of the four Stammdaten aggregates — plain JUnit, without Spring and without a database.
 *
 * <p>Four roots in one test class, because they carry the same two rules (required values,
 * stillgelegt is final) and separate files would only spell out the same check four times. What
 * differs per aggregate stands in the respective {@code @Nested} class.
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

    @Test
    void canBeChangedAgain_afterReaktivieren() {
      Lehrkraft lehrkraft = Lehrkraft.create("Anna", "Berg", "BER");
      lehrkraft.stilllegen();

      lehrkraft.reaktivieren();
      lehrkraft.rename("Anna", "Adler", "ADL");

      assertThat(lehrkraft.isStillgelegt()).isFalse();
      assertThat(lehrkraft.kuerzel()).isEqualTo("ADL");
    }

    @Test
    void reaktivieren_isIdempotent() {
      Lehrkraft lehrkraft = Lehrkraft.create("Anna", "Berg", "BER");
      lehrkraft.stilllegen();

      lehrkraft.reaktivieren();
      lehrkraft.reaktivieren();

      assertThat(lehrkraft.isStillgelegt()).isFalse();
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

    @Test
    void canBeChangedAgain_afterReaktivieren() {
      Klasse klasse = Klasse.create("5a");
      klasse.stilllegen();

      klasse.reaktivieren();
      klasse.rename("6a");

      assertThat(klasse.isStillgelegt()).isFalse();
      assertThat(klasse.name()).isEqualTo("6a");
    }

    @Test
    void reaktivieren_isIdempotent() {
      Klasse klasse = Klasse.create("5a");
      klasse.stilllegen();

      klasse.reaktivieren();
      klasse.reaktivieren();

      assertThat(klasse.isStillgelegt()).isFalse();
    }

    @Test
    void reaktivieren_ofAnActiveKlasseChangesNothing() {
      Klasse klasse = Klasse.create("5a");

      klasse.reaktivieren();

      assertThat(klasse.isStillgelegt()).isFalse();
      assertThat(klasse.name()).isEqualTo("5a");
    }

    @Test
    void canBeStillgelegtAgain_afterReaktivieren() {
      Klasse klasse = Klasse.create("5a");
      klasse.stilllegen();
      klasse.reaktivieren();

      klasse.stilllegen();

      assertThat(klasse.isStillgelegt()).isTrue();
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

    @Test
    void canBeChangedAgain_afterReaktivieren() {
      Fach fach = Fach.create("Deutsch", "D");
      fach.stilllegen();

      fach.reaktivieren();
      fach.rename("Englisch", "E");

      assertThat(fach.isStillgelegt()).isFalse();
      assertThat(fach.name()).isEqualTo("Englisch");
    }

    @Test
    void reaktivieren_isIdempotent() {
      Fach fach = Fach.create("Deutsch", "D");
      fach.stilllegen();

      fach.reaktivieren();
      fach.reaktivieren();

      assertThat(fach.isStillgelegt()).isFalse();
    }

    @Test
    void reaktivieren_ofAnActiveFachChangesNothing() {
      Fach fach = Fach.create("Deutsch", "D");

      fach.reaktivieren();

      assertThat(fach.isStillgelegt()).isFalse();
      assertThat(fach.kuerzel()).isEqualTo("D");
    }
  }

  @Nested
  class ALehrauftrag {

    private final LehrkraftId lehrkraft = LehrkraftId.generate();
    private final KlasseId klasse = KlasseId.generate();
    private final FachId fach = FachId.generate();

    @Test
    void refersToLehrkraftKlasseAndFach() {
      Lehrauftrag lehrauftrag = Lehrauftrag.erteilen(lehrkraft, klasse, fach);

      assertThat(lehrauftrag.lehrkraft()).isEqualTo(lehrkraft);
      assertThat(lehrauftrag.klasse()).isEqualTo(klasse);
      assertThat(lehrauftrag.fach()).isEqualTo(fach);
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
     * The uniqueness per (Lehrkraft, Klasse, Fach) is expressly <b>not</b> an invariant of this
     * aggregate: it spans all Lehraufträge, and an aggregate that wanted to check it would have to
     * load all of them. It stands as a constraint in the database (issue #140).
     */
    @Test
    void doesNotKnowTheUniqueness() {
      Lehrauftrag one = Lehrauftrag.erteilen(lehrkraft, klasse, fach);
      Lehrauftrag sameContent = Lehrauftrag.erteilen(lehrkraft, klasse, fach);

      assertThat(sameContent.id()).isNotEqualTo(one.id());
    }

    @Test
    void canBeStillgelegt() {
      Lehrauftrag lehrauftrag = Lehrauftrag.erteilen(lehrkraft, klasse, fach);

      lehrauftrag.stilllegen();

      assertThat(lehrauftrag.isStillgelegt()).isTrue();
    }

    @Test
    void stilllegenTwiceChangesNothing() {
      Lehrauftrag lehrauftrag = Lehrauftrag.erteilen(lehrkraft, klasse, fach);

      lehrauftrag.stilllegen();
      lehrauftrag.stilllegen();

      assertThat(lehrauftrag.isStillgelegt()).isTrue();
    }

    @Test
    void reaktivierenBringsTheSameLehrauftragBack() {
      Lehrauftrag lehrauftrag = Lehrauftrag.erteilen(lehrkraft, klasse, fach);
      lehrauftrag.stilllegen();

      lehrauftrag.reaktivieren();

      assertThat(lehrauftrag.isStillgelegt()).isFalse();
      assertThat(lehrauftrag.lehrkraft()).isEqualTo(lehrkraft);
      assertThat(lehrauftrag.klasse()).isEqualTo(klasse);
      assertThat(lehrauftrag.fach()).isEqualTo(fach);
    }

    @Test
    void reaktivierenOfAnActiveLehrauftragChangesNothing() {
      Lehrauftrag lehrauftrag = Lehrauftrag.erteilen(lehrkraft, klasse, fach);

      lehrauftrag.reaktivieren();
      lehrauftrag.reaktivieren();

      assertThat(lehrauftrag.isStillgelegt()).isFalse();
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

    /**
     * Reconstituting checks no transitions — otherwise a stillgelegter record would never come
     * back.
     */
    @Test
    void alsoComesBackStillgelegt() {
      Lehrkraft lehrkraft =
          Lehrkraft.reconstitute(LehrkraftId.generate(), 3L, "Anna", "Berg", "BER", true);

      assertThat(lehrkraft.isStillgelegt()).isTrue();
    }
  }
}
