package de.openclassware.elternsprechtag.sprechtag;

import de.openclassware.elternsprechtag.schulorganisation.application.port.in.MaintainStammdaten;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Absagen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.AngabenEntfernen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Abschliessen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.CreateSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.EditSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.DuplicateSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SendErinnerungen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SelectKlassen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Loeschen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.OpenZugangsLink;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Stornieren;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SupplementTermine;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Umbuchen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Veroeffentlichen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RevertToEntwurf;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.Anmeldefrist;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import de.openclassware.elternsprechtag.sprechtag.domain.KlasseId;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import de.openclassware.elternsprechtag.sprechtag.domain.Schulkontakt;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.Slotdauer;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import de.openclassware.elternsprechtag.sprechtag.domain.Zeitfenster;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Common fixtures and database cleanup for the service tests. Deliberately carries no Spring test
 * annotations — the concrete test classes bring {@link ServiceTest} along. Without an enclosing
 * test transaction (configured there) the fixture saves commit immediately, so that the services'
 * own transaction boundaries can be observed for real.
 *
 * <p>The cleanup in {@link #cleanDb()} is therefore not optional: the tests run against a real
 * Postgres that persists between two runs — unlike with a substituted in-memory database, no
 * teardown of a context cleans up behind them.
 *
 * <p>Because tables really are emptied here, {@link ServiceTest} points to a test database of its
 * own and not to that of the application. Whoever changes that empties the development database
 * with every test run.
 */
public abstract class AbstractServiceTest {

  /**
   * Schulkontakt of the fixtures. Not cosmetic: without it no Sprechtag can be created — neither
   * through the aggregate nor past the check constraint of the database.
   */
  protected static final String SCHULKONTAKT = "Sekretariat, Tel. 0123 456789";

  /**
   * The Stammdaten of the fixtures come into being through the use case port of the
   * Schulorganisation — the same way the import will go later. That is no detour but the reason why
   * the write side of this context does not stay untested as long as the import does not exist yet.
   */
  @Autowired protected MaintainStammdaten maintainStammdaten;

  /** The write paths to the aggregates — the same ports the use cases use. */
  @Autowired protected Sprechtage sprechtage;

  @Autowired protected Termine termine;

  @Autowired protected CreateSprechtag createSprechtag;
  @Autowired protected EditSprechtag editSprechtag;
  @Autowired protected DuplicateSprechtag duplicateSprechtag;
  @Autowired protected Loeschen loeschen;
  @Autowired protected Veroeffentlichen veroeffentlichen;
  @Autowired protected SupplementTermine supplementTermine;
  @Autowired protected Absagen absagen;
  @Autowired protected Abschliessen abschliessen;
  @Autowired protected RevertToEntwurf revertToEntwurf;
  @Autowired protected SelectKlassen selectKlassen;
  @Autowired protected ViewSprechtagOverview viewSprechtagOverview;
  @Autowired protected OpenZugangsLink openZugangsLink;

  @Autowired protected Buchen buchen;
  @Autowired protected Nachtragen nachtragen;
  @Autowired protected Stornieren stornieren;
  @Autowired protected Umbuchen umbuchen;
  @Autowired protected ViewAuswertung viewAuswertung;
  @Autowired protected ViewBuchungOptions viewBuchungOptions;
  @Autowired protected SendErinnerungen sendErinnerungen;
  @Autowired protected RecordAusfall recordAusfall;
  @Autowired protected AngabenEntfernen angabenEntfernen;

  /**
   * Only for cleaning up and for collecting aggregates one after the other — never for assertions.
   */
  @Autowired protected JdbcTemplate jdbc;

  // AFTER every test as well, not only before it: the database outlives the test run. If the
  // service tests only cleaned up before themselves, the fixture of the last test of each class
  // would be left lying around — for every other test class of the suite and for every further `mvn
  // verify`. DemoSeedSmokeTest has already failed because of that once (a leftover Klasse "5a"
  // collided with the seed).
  @BeforeEach
  @AfterEach
  void cleanDb() {
    // Order safe for foreign keys. No aggregate port has a `deleteAll` and none should get one: in
    // operation, deleting is hardly ever an operation — Stammdaten are stillgelegt, Sprechtage
    // abgesagt; only an Entwurf disappears, one at a time (#132). The tables are emptied here as
    // what they are, and that stays limited to the test setup. Zustellungen deliberately have no
    // foreign key (V12) — otherwise they would never go along.
    jdbc.update("delete from zustellungen");
    jdbc.update("delete from buchungen");
    jdbc.update("delete from termin");
    jdbc.update("delete from sprechtage_klassen");
    jdbc.update("delete from sprechtage");
    jdbc.update("delete from lehrauftrag");
    jdbc.update("delete from klassen");
    jdbc.update("delete from faecher");
    jdbc.update("delete from lehrer");
  }

  /** All Termin aggregates of the database, chronological. */
  protected List<Termin> allTermine() {
    return jdbc.queryForList("select id from termin order by startzeit", UUID.class).stream()
        .map(id -> termine.load(TerminId.of(id)).orElseThrow())
        .toList();
  }

  /** The Termine of exactly this Lehrkraft, chronological. */
  protected List<Termin> termineOf(UUID lehrkraftId) {
    LehrkraftId lehrkraft = LehrkraftId.of(lehrkraftId);
    return allTermine().stream().filter(termin -> termin.lehrkraft().equals(lehrkraft)).toList();
  }

  /**
   * Carries out the Storno of the first active Buchung to which {@code match} applies — through the
   * aggregate, not by UPDATE, so that the tests go the same way as the application.
   */
  protected void stornieren(Predicate<Buchung> match) {
    for (Termin termin : allTermine()) {
      for (Buchung buchung : termin.buchungen()) {
        if (buchung.isActive() && match.test(buchung)) {
          termin.stornieren(buchung.id());
          termine.save(termin);
          return;
        }
      }
    }
    throw new IllegalStateException("No matching active Buchung found");
  }

  /** All Buchungen of all Termine, chronological by Termin. */
  protected List<Buchung> allBuchungen() {
    return allTermine().stream().flatMap(termin -> termin.buchungen().stream()).toList();
  }

  // The Stammdaten fixtures return ids, no aggregates: the aggregates of the Schulorganisation
  // belong to their context, and what this one needs here is exactly the reference the application
  // also passes across the boundary.

  protected UUID persistFach(String name, String kuerzel) {
    return maintainStammdaten.createFach(name, kuerzel);
  }

  protected UUID persistLehrkraft(String firstName, String lastName, String kuerzel) {
    return maintainStammdaten.createLehrkraft(firstName, lastName, kuerzel);
  }

  protected UUID persistKlasse(String name) {
    return maintainStammdaten.createKlasse(name);
  }

  protected UUID persistLehrauftrag(UUID lehrkraft, UUID klasse, UUID fach) {
    return maintainStammdaten.lehrauftragErteilen(lehrkraft, klasse, fach);
  }

  /**
   * A Sprechtag in the desired status, directly through the aggregate repository — <b>without</b>
   * creating the Termine. The way through the use cases is open to the tests where it is to be
   * checked; as a fixture it would only be a detour and would bring along Termine the test did not
   * order.
   */
  protected Sprechtag persistSprechtag(
      String title,
      LocalDate date,
      LocalTime start,
      LocalTime end,
      int slotMinutes,
      SprechtagStatus status,
      UUID... klassen) {
    return persistSprechtag(title, null, date, start, end, slotMinutes, status, klassen);
  }

  /** As above, with location — only the dispatch of the Buchungsbestätigung needs it. */
  protected Sprechtag persistSprechtag(
      String title,
      String location,
      LocalDate date,
      LocalTime start,
      LocalTime end,
      int slotMinutes,
      SprechtagStatus status,
      UUID... klassen) {
    return persistSprechtag(
        title, location, date, start, end, slotMinutes, status, ErinnerungLeadTime.KEINE, klassen);
  }

  /** As above, with Erinnerung lead time — only the Erinnerung scheduler needs it. */
  protected Sprechtag persistSprechtag(
      String title,
      String location,
      LocalDate date,
      LocalTime start,
      LocalTime end,
      int slotMinutes,
      SprechtagStatus status,
      ErinnerungLeadTime erinnerungLeadTime,
      UUID... klassen) {
    Sprechtag sprechtag =
        Sprechtag.createEntwurf(
            title,
            location,
            null,
            Schulkontakt.of(SCHULKONTAKT),
            date,
            new Zeitfenster(start, end),
            Slotdauer.ofMinutes(slotMinutes),
            Arrays.stream(klassen).map(KlasseId::of).toList(),
            erinnerungLeadTime,
            Anmeldefrist.DEFAULT);
    switch (status) {
      case ENTWURF -> {}
      case VEROEFFENTLICHT -> sprechtag.veroeffentlichen();
      case ABGESAGT -> {
        sprechtag.veroeffentlichen();
        sprechtag.absagen();
      }
      case ABGESCHLOSSEN -> {
        sprechtag.veroeffentlichen();
        sprechtag.abschliessenIfPast(sprechtag.endTime().plusMinutes(1));
      }
    }
    // The domain events of the fixture belong to nobody: they are not the operation the test
    // checks.
    sprechtag.pullDomainEvents();
    sprechtage.save(sprechtag);
    return sprechtag;
  }

  /** The stored state of a Sprechtag — to be loaded anew after every write. */
  protected Sprechtag loadSprechtag(UUID id) {
    return sprechtage
        .load(SprechtagId.of(id))
        .orElseThrow();
  }

  /**
   * Sets a stored, veröffentlichter Sprechtag abgeschlossen as if its end time had passed — the
   * only way there is that of the daily job (#166).
   */
  protected void abschliessen(UUID id) {
    Sprechtag sprechtag = loadSprechtag(id);
    if (!sprechtag.abschliessenIfPast(sprechtag.endTime().plusMinutes(1))) {
      throw new IllegalStateException("Cannot abschließen in status " + sprechtag.status());
    }
    sprechtage.save(sprechtag);
  }
}
