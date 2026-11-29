package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Use Case: die Sprechtage des Organizers als Liste — Übersicht und Verwaltung.
 *
 * <p>Ein Read-Modell: Es entsteht aus dem Query-Port dieses Kontexts und den Klassennamen aus der
 * Schulorganisation, in Java zusammengefügt. Es darf veraltet sein; jede Entscheidung darauf wird
 * beim Schreiben am Aggregat erneut geprüft (ADR 0003).
 */
public interface ViewSprechtagOverview {

  /** Alle Sprechtage, nach Datum aufsteigend. */
  List<SprechtagRow> all();

  /**
   * Eine Zeile der Übersicht — genau das, was Tabelle und Karten rendern. {@code ort} darf
   * {@code null} sein; {@code klassen} sind die Namen, alphabetisch. {@code datenfrist} ist
   * {@code null}, wo der Anonymisierungs-Lauf nie hinkommt: bei Entwürfen und Veröffentlichten.
   *
   * <p>{@code nichtErreicht} zählt die Nachrichten, die ihre Familie nicht erreicht haben (Issue
   * #110) — nach derselben Regel und in derselben Einheit wie die Liste in der Auswertung, auf die
   * der Hinweis führt. {@code 0}: kein Hinweis.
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
      List<String> klassen,
      Datenfrist datenfrist,
      int notReached) {}

  /**
   * Die Vorwarnung vor der Anonymisierung (Issue #128): bis wann die personenbezogenen Angaben
   * eines abgeschlossenen oder abgesagten Sprechtags noch vorhanden sind — oder, nach dem Lauf, seit
   * wann nicht mehr. Ein Feld mit {@link Type} statt zweier Daten: „noch da" und „entfernt" zugleich
   * gibt es nicht.
   */
  record Datenfrist(Type type, LocalDate date) {

    public enum Type {
      /** {@code datum} ist der letzte Tag, an dem die Angaben sicher noch vorhanden sind. */
      AVAILABLE_UNTIL,
      /** {@code datum} ist der Tag, an dem der Lauf den Sprechtag anonymisiert hat. */
      REMOVED_ON
    }
  }
}
