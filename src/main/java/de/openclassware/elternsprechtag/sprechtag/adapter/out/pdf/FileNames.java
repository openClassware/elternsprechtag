package de.openclassware.elternsprechtag.sprechtag.adapter.out.pdf;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter.Header;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter.Sheet;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Die Namen der Druckdateien: vorn der Stand des Exports, dann der Sprechtag, dann die Lehrkraft —
 * {@code 2026-10-02_1437_Herbstsprechtag_KRA.pdf} im ZIP
 * {@code 2026-10-02_1437_Herbstsprechtag_Tagesplaene.zip}. Der Stand vorn sortiert mehrere Exporte
 * nach Version und verhindert, dass ein neuer Download einen alten überschreibt; den Sprechtag
 * erkennt man am Titel. Die Uhrzeit steht ohne Doppelpunkt, den Windows im Namen nicht nimmt.
 *
 * <p>Die Lehrkraft steht als Kürzel im Namen — der Bezeichner, den eine Schule kennt. Fehlt es
 * (eine Lehrkraft, die nur noch aus einer Buchung bekannt ist), steht ersatzweise ihr Name da.
 *
 * <p>Titel und Name werden auf je {@value #MAX_LENGTH} Zeichen gekürzt. Das ist keine
 * Kosmetik: Der Windows-Explorer entpackt in einen Ordner mit dem ZIP-Namen, der Titel steht im
 * Pfad also zweimal — ungekürzt (bis zu 255 Zeichen) risse das die 260 Zeichen von MAX_PATH, und
 * das Entpacken bräche ab oder ließe Dateien stillschweigend aus. Der volle Text steht ohnehin im
 * Kopf des Blatts.
 *
 * <p>Umlaute bleiben, das ZIP schreibt UTF-8. Ersetzt wird, was ein Dateisystem nicht nimmt, dazu
 * Leerraum und Komma — aus „Müller, Anna" wird {@code Müller-Anna}.
 */
final class FileNames {

  static final int MAX_LENGTH = 40;

  /** Kein Anzeigeformat, sondern ein Namensbestandteil — deshalb nicht in {@code Formats}. */
  private static final DateTimeFormatter AS_OF = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm");
  private static final Pattern DISALLOWED = Pattern.compile("[\\\\/:*?\"<>|,\\s\\p{Cntrl}]+");
  private static final Pattern REPEATED = Pattern.compile("-{2,}");

  private FileNames() {}

  static String plan(Header header, Sheet sheet, LocalDateTime asOf) {
    String lehrkraft = sanitized(sheet.kuerzel());
    if (lehrkraft.isEmpty()) {
      lehrkraft = sanitized(sheet.displayName());
    }
    return join(asOf.format(AS_OF), sanitized(header.title()), lehrkraft) + ".pdf";
  }

  static String plans(Header header, String word, LocalDateTime asOf) {
    return join(asOf.format(AS_OF), sanitized(header.title()), sanitized(word)) + ".zip";
  }

  /**
   * Hängt {@code -2}, {@code -3} … an, wenn der Name im ZIP schon vergeben ist — zwei Lehrkräfte mit
   * gleichem Kürzel ließen den ZIP-Bau sonst mit einer {@code ZipException} abbrechen.
   */
  static String unique(String name, Set<String> taken) {
    String candidate = name;
    int dot = name.lastIndexOf('.');
    for (int number = 2; !taken.add(candidate); number++) {
      candidate = name.substring(0, dot) + "-" + number + name.substring(dot);
    }
    return candidate;
  }

  /** Ersetzt Unzulässiges durch {@code -} und kürzt auf die Höchstlänge — in Zeichen, nicht Bytes. */
  static String sanitized(String text) {
    if (text == null) {
      return "";
    }
    String replaced =
        REPEATED.matcher(DISALLOWED.matcher(text.strip()).replaceAll("-")).replaceAll("-");
    if (replaced.codePointCount(0, replaced.length()) > MAX_LENGTH) {
      replaced = replaced.substring(0, replaced.offsetByCodePoints(0, MAX_LENGTH));
    }
    // Windows verträgt keinen Punkt am Namensende; Bindestriche an den Rändern sind nur Rauschen.
    return replaced.replaceAll("^[-.]+|[-.]+$", "");
  }

  private static String join(String... parts) {
    List<String> present = new ArrayList<>();
    for (String part : parts) {
      if (!part.isEmpty()) {
        present.add(part);
      }
    }
    return String.join("_", present);
  }
}
