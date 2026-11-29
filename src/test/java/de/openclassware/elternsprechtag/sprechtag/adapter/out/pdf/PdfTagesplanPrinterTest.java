package de.openclassware.elternsprechtag.sprechtag.adapter.out.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.PrintTagesplan.PrintedFile;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter.Header;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter.Row;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter.Sheet;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

/**
 * The PDF adapter without Spring and without a database: what stands on the sheet is read back
 * through the text extraction of OpenPDF. The content is checked, not the layout — a comparison of
 * the bytes would break on timestamp and font metrics.
 */
class PdfTagesplanPrinterTest {

  private static final LocalDateTime AS_OF = LocalDateTime.of(2026, 10, 2, 14, 37);
  private static final Header HEADER =
      new Header("Herbstsprechtag", LocalDate.of(2026, 11, 12), "Aula Nordbau", null);
  private static final String PDF_MUELLER = "2026-10-02_1437_Herbstsprechtag_MÜL.pdf";

  private final PdfTagesplanPrinter printer = new PdfTagesplanPrinter();

  private static Row vergeben(LocalTime time, String schueler, String eltern, String notiz) {
    return new Row(time, false, schueler, "5a", "Deutsch", eltern, notiz, null);
  }

  private static Row buchbar(LocalTime time) {
    return new Row(time, true, null, null, null, null, null, null);
  }

  private static Sheet mueller(Row... rows) {
    return new Sheet("MÜL", "Müller, Anna", List.of(rows));
  }

  /** The text of the only PDF in the ZIP — for the tests that print just one sheet. */
  private String onlySheet(Sheet sheet) throws IOException {
    return onlySheet(HEADER, sheet);
  }

  private String onlySheet(Header header, Sheet sheet) throws IOException {
    Map<String, byte[]> entries =
        unpack(printer.printBundle(header, List.of(sheet), AS_OF).content());
    assertThat(entries).hasSize(1);
    return text(entries.values().iterator().next());
  }

  @Test
  void sheet_carriesHeaderAsOfAndAllSlots() throws IOException {
    String text =
        onlySheet(
            mueller(
                vergeben(LocalTime.of(15, 0), "Lena Schmidt", "Petra Schmidt", "Mathe-Sorgen"),
                buchbar(LocalTime.of(15, 10))));

    assertThat(text)
        .contains("Müller, Anna", "MÜL")
        .contains("Herbstsprechtag", "12. November 2026", "Ort: Aula Nordbau")
        .contains("Stand: 02.10.2026, 14:37")
        .contains("15:00", "Lena Schmidt", "5a", "Deutsch", "Petra Schmidt", "Mathe-Sorgen")
        .contains("15:10", "frei")
        .contains("Eigene Notizen")
        .contains("Seite 1 von 1");
  }

  @Test
  void withoutLocation_theLocationIsOmitted() throws IOException {
    Header withoutLocation = new Header("Herbstsprechtag", LocalDate.of(2026, 11, 12), null, null);

    assertThat(onlySheet(withoutLocation, mueller()))
        .contains("Herbstsprechtag")
        .doesNotContain("Ort:");
  }

  @Test
  void entfernteAngaben_showTheRemarkInsteadOfTheNotiz() throws IOException {
    Sheet sheet =
        mueller(
            new Row(LocalTime.of(15, 0), false, "Schüler 1", "5a", "D", "Eltern 1", null,
                LocalDate.of(2026, 9, 30)));

    // The remark wraps in the narrow Notiz column.
    String text = onlySheet(sheet).replaceAll("\\s+", " ");

    assertThat(text).contains("Angaben entfernt am 30. September 2026");
  }

  @Test
  void anonymisierterSprechtag_explainsThePlaceholders() throws IOException {
    Header anonymisiert =
        new Header("Herbstsprechtag", LocalDate.of(2026, 11, 12), null, LocalDate.of(2027, 3, 1));

    assertThat(onlySheet(anonymisiert, mueller()))
        .contains("Personenbezogene Angaben am 1. März 2027 entfernt");
  }

  @Test
  void sheetWithoutSlots_saysSo() throws IOException {
    assertThat(onlySheet(mueller())).contains("Müller, Anna", "Keine Termine", "Seite 1 von 1");
  }

  @Test
  void namesOutsideWinAnsi_reachTheSheetIntact() throws IOException {
    Sheet sheet = mueller(vergeben(LocalTime.of(15, 0), "Ayşe Yılmaz", "Łukasz Wójcik", null));

    assertThat(onlySheet(sheet)).contains("Ayşe Yılmaz", "Łukasz Wójcik");
  }

  @Test
  void manyRows_wrapWithHeaderRowAndPageNumberOnEveryPage() throws IOException {
    Row[] rows =
        IntStream.range(0, 30)
            .mapToObj(
                i ->
                    vergeben(
                        LocalTime.of(14, 0).plusMinutes(10L * i),
                        "Kind " + i,
                        "Eltern " + i,
                        "Eine längere Notiz, die in ihrer Zelle umbrechen muss, Nummer " + i))
            .toArray(Row[]::new);
    byte[] pdf =
        unpack(printer.printBundle(HEADER, List.of(mueller(rows)), AS_OF).content())
            .get(PDF_MUELLER);

    PdfReader reader = new PdfReader(pdf);
    int pages = reader.getNumberOfPages();
    assertThat(pages).isGreaterThan(1);
    PdfTextExtractor extractor = new PdfTextExtractor(reader);
    for (int page = 1; page <= pages; page++) {
      assertThat(extractor.getTextFromPage(page))
          .contains("Schüler/in", "Eigene Notizen")
          .contains("Müller, Anna · Stand: 02.10.2026, 14:37")
          .contains("Seite " + page + " von " + pages);
    }
    assertThat(text(pdf)).contains("Kind 0", "Kind 29");
  }

  @Test
  void zip_containsOnePdfPerSheet_evenAnEmptyOne() throws IOException {
    Sheet berg = new Sheet("BER", "Berg, Tom", List.of());

    PrintedFile file =
        printer.printBundle(
            HEADER,
            List.of(mueller(vergeben(LocalTime.of(15, 0), "Lena Schmidt", "Petra", null)), berg),
            AS_OF);

    assertThat(file.name()).isEqualTo("2026-10-02_1437_Herbstsprechtag_Tagesplaene.zip");
    assertThat(file.mediaType()).isEqualTo("application/zip");
    Map<String, byte[]> entries = unpack(file.content());
    assertThat(entries.keySet())
        .containsExactly(PDF_MUELLER, "2026-10-02_1437_Herbstsprechtag_BER.pdf");
    assertThat(text(entries.get("2026-10-02_1437_Herbstsprechtag_BER.pdf")))
        .contains("Berg, Tom", "Keine Termine");
  }

  @Test
  void zip_makesDuplicateNamesUnique() throws IOException {
    PrintedFile file = printer.printBundle(HEADER, List.of(mueller(), mueller()), AS_OF);

    assertThat(unpack(file.content()).keySet())
        .containsExactly(PDF_MUELLER, "2026-10-02_1437_Herbstsprechtag_MÜL-2.pdf");
  }

  @Test
  void fileName_withoutKuerzel_takesTheName() {
    Sheet withoutKuerzel = new Sheet(null, "Kramer, Jan", List.of());

    assertThat(FileNames.plan(HEADER, withoutKuerzel, AS_OF))
        .isEqualTo("2026-10-02_1437_Herbstsprechtag_Kramer-Jan.pdf");
  }

  @Test
  void fileNames_shortenTheTitleAndReplaceDisallowedCharacters() {
    String longTitle = "Elternsprechtag: Jahrgänge 5/6 * Schuljahr 2026/27 — zweiter Termin";
    Header header = new Header(longTitle, LocalDate.of(2026, 11, 12), null, null);
    Sheet sheet = new Sheet("Ö", "Egal", List.of());

    String name = FileNames.plan(header, sheet, AS_OF);

    assertThat(name).isEqualTo("2026-10-02_1437_Elternsprechtag-Jahrgänge-5-6-Schuljahr_Ö.pdf");
    assertThat(name).doesNotContainPattern("[\\\\/:*?\"<>|\\s]");
  }

  @Test
  void fileNames_shortenALongName() {
    assertThat(FileNames.sanitized("Sehr-Langer-Doppelname-Von-Und-Zu, Anna-Maria Theresia"))
        .isEqualTo("Sehr-Langer-Doppelname-Von-Und-Zu-Anna-M");
  }

  private static String text(byte[] pdf) throws IOException {
    PdfReader reader = new PdfReader(pdf);
    PdfTextExtractor extractor = new PdfTextExtractor(reader);
    List<String> pages = new ArrayList<>();
    for (int page = 1; page <= reader.getNumberOfPages(); page++) {
      pages.add(extractor.getTextFromPage(page));
    }
    return String.join("\n", pages);
  }

  private static Map<String, byte[]> unpack(byte[] zip) throws IOException {
    Map<String, byte[]> entries = new LinkedHashMap<>();
    try (ZipInputStream input = new ZipInputStream(new ByteArrayInputStream(zip))) {
      for (ZipEntry entry = input.getNextEntry(); entry != null;
          entry = input.getNextEntry()) {
        entries.put(entry.getName(), input.readAllBytes());
      }
    }
    return entries;
  }
}
