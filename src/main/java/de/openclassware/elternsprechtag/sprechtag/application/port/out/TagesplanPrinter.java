package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.PrintTagesplan.PrintedFile;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Ausgangsport: setzt Tagespläne als Dateien (Issue #120). Hinter ihm liegt die PDF-Bibliothek —
 * die Anwendung kennt nur Blätter und Bytes.
 *
 * <p>Auch die Dateinamen entstehen hier, nicht im Use Case: Sie tragen übersetzte Wörter, und die
 * Übersetzungen sind Sache der Adapter.
 */
public interface TagesplanPrinter {

  /** Ein ZIP mit einem PDF je Blatt. {@code stand} steht im Kopf jedes Blatts und vorn im Namen. */
  PrintedFile printBundle(Header header, List<Sheet> sheets, LocalDateTime asOf);

  /**
   * Was vom Sprechtag auf jedes Blatt gehört. {@code ort} darf {@code null} sein;
   * {@code anonymisiertAm} ist der Tag des Anonymisierungs-Laufs oder {@code null} — dann erklärt
   * ein Vermerk auf dem Blatt die Platzhalter, wie der Hinweis in der Auswertung.
   */
  record Header(String title, LocalDate date, String location, LocalDate anonymisiertAm) {}

  /** Das Blatt einer Lehrkraft: ihre Slots chronologisch. {@code kuerzel} darf fehlen. */
  record Sheet(String kuerzel, String displayName, List<Row> rows) {}

  /**
   * Ein Slot. Ist er frei, sind alle Angaben zur Familie {@code null}. {@code entferntAm} ist der
   * Tag, an dem die Angaben dieser Familie gefallen sind — nur gesetzt, solange nicht ohnehin der
   * ganze Sprechtag anonymisiert ist. Eine E-Mail-Adresse gibt es hier nicht: Das Blatt bleibt im
   * Klassenzimmer liegen.
   */
  record Row(
      LocalTime startTime,
      boolean buchbar,
      String schuelerName,
      String klasse,
      String fach,
      String elternName,
      String notiz,
      LocalDate anonymisiertAm) {}
}
