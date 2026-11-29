package de.openclassware.elternsprechtag.sprechtag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import de.openclassware.elternsprechtag.SprechtagKontextTestConfig;
import de.openclassware.elternsprechtag.sprechtag.AbstractServiceTest;
import de.openclassware.elternsprechtag.sprechtag.FakeBenachrichtigungen;
import de.openclassware.elternsprechtag.sprechtag.ServiceTest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.NotReached;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import de.openclassware.elternsprechtag.sprechtag.domain.MailType;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * Der Zustellzustand (Issue #110) über den ganzen Weg: Ein Vorgang wird festgeschrieben, sein
 * Ereignis stößt nach dem Commit den Versand an, der Use Case hält den Ausgang fest — und Auswertung
 * wie Übersicht zeigen, wen die Nachricht nicht erreicht hat.
 *
 * <p>Der Versand selbst ist die {@link FakeBenachrichtigungen Attrappe}: Sie bündelt je Adresse und
 * Kind wie der echte und lässt einzelne Adressen scheitern. Formuliert wird hier nichts; das prüfen die
 * Versand-Tests unter {@code adapter.out.mail}. Die feineren Regeln der Liste (Storno, Anonymisierung,
 * Ersetzen) stehen im Persistenztest der Leseseite.
 */
@ServiceTest
@Import(SprechtagKontextTestConfig.class)
class BenachrichtigenTest extends AbstractServiceTest {

  // In der Zukunft: Der Elternlink bucht nur bis zum Anmeldeschluss (Issue #122).
  private static final LocalDate DATUM = LocalDate.of(2099, 7, 20);

  @Autowired private FakeBenachrichtigungen versand;

  @BeforeEach
  void resetVersand() {
    versand.reset();
  }

  private record Fixture(Sprechtag sprechtag, UUID lehrauftrag) {}

  private Fixture veroeffentlichterSprechtag(LocalDate datum, ErinnerungLeadTime vorlauf) {
    UUID klasse = persistKlasse("5a");
    UUID lehrkraft = persistLehrkraft("Anna", "Berg", "BER");
    UUID lehrauftrag = persistLehrauftrag(lehrkraft, klasse, persistFach("Deutsch", "D"));
    Sprechtag sprechtag =
        persistSprechtag(
            "Frühling",
            null,
            datum,
            LocalTime.of(14, 0),
            LocalTime.of(15, 0),
            15,
            SprechtagStatus.ENTWURF,
            vorlauf,
            klasse);
    veroeffentlichen.veroeffentlichen(sprechtag.id().value());
    return new Fixture(sprechtag, lehrauftrag);
  }

  private Fixture veroeffentlichterSprechtag() {
    return veroeffentlichterSprechtag(DATUM, ErinnerungLeadTime.KEINE);
  }

  private void buche(UUID lehrauftrag, Termin termin, String kind, String email) {
    buchen.buchen(
        new BuchungRequest(
            "Eltern " + kind,
            kind,
            email,
            List.of(new BuchungsWunsch(lehrauftrag, termin.id().value(), null))));
  }

  private List<NotReached> nichtErreicht(Fixture f) {
    return auswerten.viewAuswertung(f.sprechtag().id().value()).orElseThrow().notReached();
  }

  private int hinweisInDerUebersicht(Fixture f) {
    return sprechtagsuebersicht.all().stream()
        .filter(zeile -> zeile.id().equals(f.sprechtag().id().value()))
        .findFirst()
        .orElseThrow()
        .notReached();
  }

  @Test
  void gescheiterteBestaetigung_stehtInDerAuswertung_undZaehltInDerUebersicht() {
    Fixture f = veroeffentlichterSprechtag();
    versand.scheitertFuer.add("mueler@exmaple.com");

    buche(f.lehrauftrag(), alleTermine().get(0), "Lena Müller", "mueler@exmaple.com");

    assertThat(nichtErreicht(f))
        .singleElement()
        .satisfies(
            eintrag -> {
              assertThat(eintrag.type()).isEqualTo(MailType.BESTAETIGUNG);
              assertThat(eintrag.email()).isEqualTo("mueler@exmaple.com");
              assertThat(eintrag.schuelerName()).isEqualTo("Lena Müller");
              assertThat(eintrag.klasse()).isEqualTo("5a");
              assertThat(eintrag.elternNames()).containsExactly("Eltern Lena Müller");
            });
    assertThat(hinweisInDerUebersicht(f)).isEqualTo(1);
  }

  @Test
  void zugestellteBestaetigung_hinterlaesstKeinenEintrag() {
    Fixture f = veroeffentlichterSprechtag();

    buche(f.lehrauftrag(), alleTermine().get(0), "Lena Müller", "mueller@example.com");

    assertThat(nichtErreicht(f)).isEmpty();
    assertThat(hinweisInDerUebersicht(f)).isZero();
  }

  @Test
  void gescheiterteAbsage_anGeteilteAdresse_istJeKindEinEintrag() {
    Fixture f = veroeffentlichterSprechtag();
    List<Termin> slots = alleTermine();
    buche(f.lehrauftrag(), slots.get(0), "Lena Müller", "mueller@example.com");
    buche(f.lehrauftrag(), slots.get(1), "Tom Müller", "mueller@example.com");
    buche(f.lehrauftrag(), slots.get(2), "Kai Schmidt", "schmidt@example.com");
    versand.scheitertFuer.add("mueller@example.com");

    absagen.absagen(f.sprechtag().id().value());

    assertThat(nichtErreicht(f))
        .extracting(NotReached::type, NotReached::schuelerName)
        .containsExactly(
            tuple(MailType.ABSAGE, "Lena Müller"), tuple(MailType.ABSAGE, "Tom Müller"));
    assertThat(hinweisInDerUebersicht(f)).isEqualTo(2);
  }

  @Test
  void gescheiterteAusfallNachricht_bleibtSichtbar_obwohlDieBuchungEntfallenIst() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = alleTermine().get(0);
    buche(f.lehrauftrag(), termin, "Lena Müller", "mueller@example.com");
    versand.scheitertFuer.add("mueller@example.com");

    entfallenLassen.recordAusfall(List.of(termin.id().value()));

    assertThat(nichtErreicht(f)).extracting(NotReached::type).containsExactly(MailType.AUSFALL);
  }

  @Test
  void entfernteAngaben_nehmenDenEintragAusDerListe() {
    Fixture f = veroeffentlichterSprechtag();
    Termin termin = alleTermine().get(0);
    buche(f.lehrauftrag(), termin, "Lena Müller", "mueller@example.com");
    versand.scheitertFuer.add("mueller@example.com");
    entfallenLassen.recordAusfall(List.of(termin.id().value()));
    Buchung entfallen = alleBuchungen().get(0);

    angabenEntfernen.angabenEntfernen(entfallen.id().value());

    assertThat(nichtErreicht(f)).isEmpty();
  }

  /** Die Vormerkung am Aggregat bleibt der Schutz gegen Doppelversand — auch beim Fehlschlag. */
  @Test
  void gescheiterteErinnerung_stehtInDerListe_undWirdNichtWiederholt() {
    Fixture f =
        veroeffentlichterSprechtag(LocalDate.now().plusDays(1), ErinnerungLeadTime.EIN_TAG);
    buche(f.lehrauftrag(), alleTermine().get(0), "Lena Müller", "mueller@example.com");
    versand.scheitertFuer.add("mueller@example.com");

    int erinnert = erinnern.sendErinnerungen();
    int zweiterLauf = erinnern.sendErinnerungen();

    assertThat(erinnert).isEqualTo(1);
    assertThat(zweiterLauf).isZero();
    assertThat(nichtErreicht(f)).extracting(NotReached::type).containsExactly(MailType.ERINNERUNG);
  }
}
