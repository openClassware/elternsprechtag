package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Query-Port der Sprechtagseite: handgeschriebenes SQL an den Aggregaten vorbei — der Leseweg. Die
 * Übersicht des Organizers zeigt Dutzende Sprechtage; sie über Aggregate zu bauen hieße, jedes
 * einzeln zu laden.
 *
 * <p>Die Zeilen tragen die Klassen nur als Id-Liste. Die <em>Namen</em> der Klassen gehören der
 * Schulorganisation, und kein SQL joint über die Kontextgrenze (ADR 0003) — zusammengefügt wird im
 * Use Case.
 */
public interface SprechtagQueries {

  /** Alle Sprechtage, nach Datum aufsteigend. */
  List<SprechtagRow> all();

  /** Die Kopfdaten eines Sprechtags — was Auswertung, Buchungsoptionen und Mailversand brauchen. */
  Optional<Header> header(SprechtagId id);

  /**
   * Veröffentlichte Sprechtage mit gesetztem Erinnerungsvorlauf — die Kandidaten eines
   * Scheduler-Laufs (Issue #107). Ob der Vorlauf an genau diesem Tag fällig ist, entscheidet
   * {@link ErinnerungLeadTime#isDueOn}, nicht dieses Statement: Die Tageslogik ist
   * Domänenregel, kein SQL-Filter.
   */
  List<ErinnerungCandidate> withErinnerung();

  /**
   * Veröffentlichte Sprechtage, deren Datum nicht nach {@code heute} liegt — die Kandidaten eines
   * Abschluss-Laufs (Issue #124). Ob die Endzeit wirklich verstrichen ist, entscheidet
   * {@code Sprechtag#abschliessenIfPast}, nicht dieses Statement.
   */
  List<SprechtagId> abschlussCandidates(LocalDate today);

  /**
   * Noch nicht anonymisierte Sprechtage außer Entwürfen, deren Datum nicht nach {@code
   * spaetestensAm} liegt — die Kandidaten eines Anonymisierungs-Laufs (Issue #126). Ob die
   * Aufbewahrungsfrist ab der Endzeit wirklich verstrichen ist, entscheidet {@code
   * Sprechtag#istAnonymisierungFaellig}, nicht dieses Statement.
   */
  List<SprechtagId> anonymisierungCandidates(LocalDate latestDate);

  /**
   * Eine Zeile der Organizer-Übersicht. {@code ort} darf {@code null} sein; {@code anonymisiertAm}
   * ist {@code null}, solange der Anonymisierungs-Lauf den Sprechtag nicht vollständig erledigt hat
   * — die Liste warnt dann noch vor ihm (Issue #128).
   */
  record SprechtagRow(
      UUID id,
      String title,
      LocalDate date,
      LocalTime start,
      LocalTime end,
      String location,
      SprechtagStatus status,
      String accessToken,
      List<UUID> klasseIds,
      LocalDateTime anonymisiertAm) {}

  /**
   * {@code ort} darf {@code null} sein; {@code schulkontakt} ist am Sprechtag Pflicht.
   *
   * <p>Der {@code status} steht mit dabei, weil die Auswertung daran hängt, ob sie überhaupt eine
   * Storno-Aktion anbietet. Er darf veraltet sein wie jedes Read-Modell — verbindlich geprüft wird
   * beim Schreiben am Aggregat.
   *
   * <p>{@code anonymisiertAm} ist {@code null}, solange der Anonymisierungs-Lauf den Sprechtag nicht
   * vollständig erledigt hat (Issue #126); die Auswertung erklärt damit die Pseudonyme (#127).
   *
   * <p>{@code accessToken} braucht die Ausfall-Mail für den Elternlink (Issue #109).
   */
  record Header(
      SprechtagId id,
      String title,
      LocalDate date,
      String location,
      String schulkontakt,
      SprechtagStatus status,
      String accessToken,
      List<UUID> klasseIds,
      LocalDateTime anonymisiertAm) {}

  /** Ein Kandidat für {@link #withErinnerung()} — Datum und Vorlauf, mehr braucht der Scheduler nicht. */
  record ErinnerungCandidate(
      SprechtagId id, LocalDate date, ErinnerungLeadTime erinnerungLeadTime) {}
}
