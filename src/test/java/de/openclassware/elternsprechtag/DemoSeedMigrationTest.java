package de.openclassware.elternsprechtag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.OpenZugangsLink;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.OpenZugangsLink.Zugangsstand;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.BuchungRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.LehrkraftPlan;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.NotReached;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.SprechtagAuswertung;
import de.openclassware.elternsprechtag.sprechtag.domain.MailType;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Records what a freshly set up demo instance finds: the same migration chain as a school instance
 * and behind it the demo data from {@code db/demo/R__demo_stammdaten.sql} — Stammdaten and one
 * Sprechtag in every state.
 *
 * <p>The seed hangs on a single line — {@code spring.flyway.locations} in {@code
 * application-demo.properties}. If {@code db/demo} drops out there, the application still starts
 * without complaint, just without Stammdaten; if {@code db/migration} dropped out, the schema would
 * be missing. Both would otherwise only show in a running demo.
 *
 * <p>The expected numbers deliberately stand there as fixed values and not as "more than zero": the
 * demo should show exactly the same Stammdaten after every reset.
 *
 * <p>The test additionally runs under the profile {@code test}, so that it uses the test database
 * and not that of the application.
 */
@SpringBootTest(properties = "spring.flyway.clean-disabled=false")
@ActiveProfiles({"test", "demo"})
@Import(FlywayCleanSetup.class)
class DemoSeedMigrationTest {

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private OpenZugangsLink openZugangsLink;
  @Autowired private ViewAuswertung viewAuswertung;

  @Test
  void migrationChainPlusSeedYieldsTheDemoStammdaten() {
    // If the context comes up at all, the migration chain has run through. What remains is the
    // question whether the seed has run after it, too.
    assertThat(count("faecher")).isEqualTo(8);
    assertThat(count("klassen")).isEqualTo(6);
    assertThat(count("lehrer")).isEqualTo(10);
    assertThat(count("lehrauftrag")).isEqualTo(30);
  }

  /**
   * Issue #123 — one Sprechtag in every state a visitor wants to see without creating data first.
   * The data stand relative to {@code CURRENT_DATE}; the daily reset seeds anew.
   */
  @Test
  void seedBringsASprechtagInEveryState() {
    assertThat(
            jdbcTemplate.queryForList(
                "select status from sprechtage order by status", String.class))
        .containsExactly(
            "ABGESAGT", "ABGESCHLOSSEN", "ENTWURF", "VEROEFFENTLICHT", "VEROEFFENTLICHT");
    assertThat(count("termin")).isPositive();
    assertThat(count("buchungen")).isPositive();
  }

  /** Every page a Zugangs-Link can show — the user documentation photographs them all. */
  @Test
  void zugangsLinksOfTheDemoShowEveryZugangsstand() {
    assertThat(openZugangsLink.open("demo-aktiv").orElseThrow().zugangsstand())
        .isEqualTo(Zugangsstand.BUCHBAR);
    assertThat(openZugangsLink.open("demo-anmeldung-beendet").orElseThrow().zugangsstand())
        .isEqualTo(Zugangsstand.ANMELDUNG_BEENDET);
    assertThat(openZugangsLink.open("demo-abgeschlossen").orElseThrow().zugangsstand())
        .isEqualTo(Zugangsstand.VORBEI);
    assertThat(openZugangsLink.open("demo-abgesagt").orElseThrow().zugangsstand())
        .isEqualTo(Zugangsstand.ABGESAGT);
    assertThat(openZugangsLink.open("demo-entwurf").orElseThrow().zugangsstand())
        .isEqualTo(Zugangsstand.NICHT_VERFUEGBAR);
  }

  /** An Entwurf has no Termine yet — they only come into being with the Veröffentlichen. */
  @Test
  void entwurfHasNoTermine() {
    assertThat(
            jdbcTemplate.queryForObject(
                """
                select count(*) from termin t join sprechtage s on s.id = t.sprechtag_id
                 where s.status = 'ENTWURF'
                """,
                Integer.class))
        .isZero();
  }

  @Test
  void seedFillsInTheContentOfTheStammdaten() {
    // Spot check against the row counts above: the numbers alone would also survive mixed-up
    // foreign keys. What is checked is the assignment a visitor of the demo sees first — which
    // Lehrkraft teaches which Fach in which Klasse.
    assertThat(
            jdbcTemplate.queryForObject(
                """
                select count(*) from lehrauftrag la
                  join lehrer l on l.id = la.lehrer_id
                  join klassen k on k.id = la.klasse_id
                  join faecher f on f.id = la.fach_id
                 where l.nachname = 'Krause' and k.name = '5a' and f.short_name = 'D'
                """,
                Integer.class))
        .isOne();
  }

  /**
   * Issue #207 — the user documentation shows a partial Ausfall and a Familie the Ausfall mail has
   * not reached. Checked through the Auswertung, as the Organizer sees it: the Zustellung hangs on
   * a Buchung id that the seed only computes, and a miscalculation would silently leave the block
   * "Nicht erreicht" empty.
   */
  @Test
  void sprechtagWithAnmeldungBeendet_showsAusfallAndFamilieNotReached() {
    SprechtagAuswertung auswertung =
        viewAuswertung
            .viewAuswertung(UUID.fromString("00000000-0000-0000-0005-000000000002"))
            .orElseThrow();

    LehrkraftPlan wagner =
        auswertung.plans().stream()
            .filter(plan -> plan.kuerzel().equals("WAG"))
            .findFirst()
            .orElseThrow();
    assertThat(wagner.entfallenCount()).isEqualTo(8);
    assertThat(wagner.stornierte()).singleElement().matches(row -> row.entfallen());

    assertThat(auswertung.notReached())
        .singleElement()
        .extracting(NotReached::type, NotReached::schuelerName, NotReached::email)
        .containsExactly(MailType.AUSFALL, "Lina Vogel", "vogel@exmaple.org");
  }

  /**
   * Issue #208 — the user documentation shows the Tagesplan sheet of Anna Krause for the Sprechtag
   * in three days: vergebene Termine, one of them with a Notiz, and buchbare in between. On the
   * phone the search is for Hartmann, who has a Termin with two Lehrkräfte.
   */
  @Test
  void sprechtagWithAnmeldungBeendet_fillsATagesplanSheet() {
    SprechtagAuswertung auswertung =
        viewAuswertung
            .viewAuswertung(UUID.fromString("00000000-0000-0000-0005-000000000002"))
            .orElseThrow();

    LehrkraftPlan krause =
        auswertung.plans().stream()
            .filter(plan -> plan.kuerzel().equals("KRA"))
            .findFirst()
            .orElseThrow();
    assertThat(krause.rows())
        .extracting(BuchungRow::startTime, BuchungRow::schuelerName)
        .containsExactly(
            tuple(LocalTime.of(15, 0), "Noah Hartmann"),
            tuple(LocalTime.of(15, 30), "Sophie Lange"),
            tuple(LocalTime.of(16, 15), "Elias Brandt"));
    assertThat(krause.rows()).anyMatch(row -> row.notiz() != null);

    assertThat(auswertung.plans())
        .filteredOn(
            plan ->
                plan.rows().stream()
                    .anyMatch(row -> row.elternName().equals("Jens Hartmann")))
        .hasSize(2);
  }

  /**
   * Issue #209 — the user documentation shows, at the abgeschlossener Sprechtag, a Buchung whose
   * Angaben are already entfernt, and answers a request for information about Familie Wolf, which
   * besides three Termine that hold has a stornierte Buchung. Checked through the Auswertung: the
   * remark "Angaben entfernt am …" hangs on a column the seed has to set specifically.
   */
  @Test
  void abgeschlossenerSprechtag_showsEntfernteAngabenAndAStornierteBuchung() {
    SprechtagAuswertung auswertung =
        viewAuswertung
            .viewAuswertung(UUID.fromString("00000000-0000-0000-0005-000000000003"))
            .orElseThrow();

    assertThat(auswertung.anonymisiertAm()).isNull();
    assertThat(auswertung.plans())
        .flatExtracting(LehrkraftPlan::rows)
        .filteredOn(row -> row.anonymisiertAm() != null)
        .singleElement()
        .satisfies(
            row -> {
              assertThat(row.schuelerName()).startsWith("Schueler-");
              assertThat(row.notiz()).isNull();
            });

    assertThat(auswertung.plans())
        .flatExtracting(LehrkraftPlan::stornierte)
        .singleElement()
        .satisfies(
            row -> {
              assertThat(row.schuelerName()).isEqualTo("Jonas Wolf");
              assertThat(row.entfallen()).isFalse();
            });
  }

  private Integer count(String table) {
    return jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
  }
}
