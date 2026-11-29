package de.openclassware.elternsprechtag.sprechtag.adapter.out.pdf;

import com.vaadin.flow.i18n.I18NProvider;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter.Header;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter.Row;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter.Sheet;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.openpdf.text.Chunk;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.PdfStamper;
import org.openpdf.text.pdf.PdfWriter;

/**
 * Setzt das Blatt einer Lehrkraft: A4 quer, Kopf mit Lehrkraft, Sprechtag, Datum, Ort und Stand,
 * darunter alle Slots chronologisch und rechts eine leere Spalte für Handschrift.
 *
 * <p>Belegte Slots tragen die Uhrzeit fett, freie tragen den Vermerk „frei" und sonst leere Zellen
 * — Platz für eine Familie, die am Tag selbst dazukommt.
 *
 * <p>„Seite x von y" entsteht in einem zweiten Durchgang: Die Gesamtzahl kennt erst, wer fertig
 * gesetzt hat. Die Fußzeile nennt dazu Lehrkraft und Stand, damit ein loses zweites Blatt
 * zuzuordnen bleibt.
 *
 * <p>Eine Instanz setzt alle Blätter eines ZIPs — sie hält nur Schriften und Übersetzungen.
 */
final class TagesplanPdf {

  private static final Locale LOCALE = Locale.GERMANY;
  private static final float MARGIN = 36f;
  /** Rund 1,2 cm — Platz für eine handschriftliche Zeile, auch wo die Notiz leer ist. */
  private static final float MIN_ROW_HEIGHT = 34f;
  /** Zeit, Schüler, Klasse, Fach, Eltern, Notiz, Handschrift — die Handschrift bekommt ein Drittel. */
  private static final float[] COLUMNS = {7f, 14f, 7f, 9f, 14f, 17f, 32f};

  private static final Color GRAY = new Color(0x6b, 0x6b, 0x6b);
  private static final Color LINE = new Color(0xb0, 0xb0, 0xb0);
  private static final Color HEADER_BACKGROUND = new Color(0xee, 0xee, 0xee);

  private final I18NProvider i18n;
  private final Font text;
  private final Font boldText;
  private final Font smallText;
  private final Font titleText;
  private final Font remark;

  TagesplanPdf(I18NProvider i18n) {
    this.i18n = i18n;
    BaseFont regular = font("liberation/LiberationSans-Regular.ttf");
    BaseFont bold = font("liberation/LiberationSans-Bold.ttf");
    this.text = new Font(regular, 10f);
    this.boldText = new Font(bold, 10f);
    this.smallText = new Font(regular, 8f, Font.NORMAL, GRAY);
    this.titleText = new Font(bold, 16f);
    this.remark = new Font(regular, 9f, Font.ITALIC, GRAY);
  }

  byte[] render(Header header, Sheet sheet, LocalDateTime asOf) {
    String asOfText = Formats.dateTimeShort(asOf);
    return addPageNumbers(renderRaw(header, sheet, asOfText), sheet, asOfText);
  }

  private byte[] renderRaw(Header header, Sheet sheet, String asOf) {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    // Unten mehr Rand: Dort setzt der zweite Durchgang die Fußzeile hinein.
    Document document = new Document(PageSize.A4.rotate(), MARGIN, MARGIN, MARGIN, MARGIN + 14f);
    PdfWriter.getInstance(document, bytes);
    document.addTitle(sheet.displayName() + " — " + header.title());
    document.open();
    document.add(headerLines(header, sheet, asOf));
    document.add(table(sheet));
    document.close();
    return bytes.toByteArray();
  }

  private Paragraph headerLines(Header header, Sheet sheet, String asOf) {
    Paragraph headerLines = new Paragraph();
    Phrase name = new Phrase(sheet.displayName(), titleText);
    if (sheet.kuerzel() != null && !sheet.kuerzel().isBlank()) {
      name.add(new Chunk("  " + sheet.kuerzel(), text));
    }
    headerLines.add(name);
    headerLines.add(Chunk.NEWLINE);

    List<String> sprechtag = new ArrayList<>();
    sprechtag.add(header.title());
    sprechtag.add(Formats.dateLong(header.date()));
    if (header.location() != null && !header.location().isBlank()) {
      sprechtag.add(translate("print.header.location", header.location()));
    }
    headerLines.add(new Phrase(String.join(" · ", sprechtag), boldText));
    headerLines.add(Chunk.NEWLINE);
    headerLines.add(new Phrase(translate("print.header.as-of", asOf), text));
    if (header.anonymisiertAm() != null) {
      headerLines.add(Chunk.NEWLINE);
      headerLines.add(
          new Phrase(
              translate("print.header.anonymisiert", Formats.dateLong(header.anonymisiertAm())),
              remark));
    }
    headerLines.setSpacingAfter(12f);
    return headerLines;
  }

  private PdfPTable table(Sheet sheet) {
    PdfPTable table = new PdfPTable(COLUMNS);
    table.setWidthPercentage(100f);
    // Die Kopfzeile wiederholt sich auf jeder Folgeseite.
    table.setHeaderRows(1);
    for (String key :
        List.of(
            "auswertung.table.time",
            "auswertung.table.schueler",
            "auswertung.table.klasse",
            "auswertung.table.fach",
            "auswertung.table.eltern",
            "auswertung.table.notiz",
            "print.table.handwriting")) {
      PdfPCell cell = cell(new Phrase(translate(key), boldText));
      cell.setBackgroundColor(HEADER_BACKGROUND);
      table.addCell(cell);
    }
    if (sheet.rows().isEmpty()) {
      PdfPCell empty = cell(new Phrase(translate("print.empty"), remark));
      empty.setColspan(COLUMNS.length);
      empty.setMinimumHeight(MIN_ROW_HEIGHT);
      table.addCell(empty);
      return table;
    }
    for (Row row : sheet.rows()) {
      addRow(table, row);
    }
    return table;
  }

  private void addRow(PdfPTable table, Row row) {
    if (row.buchbar()) {
      // Ein freier Slot ist Platz für den Nachtrag am Tag selbst: Uhrzeit und Vermerk, die übrigen
      // Zellen bleiben leer — das Raster führt die Hand.
      table.addCell(contentCell(new Phrase(Formats.time(row.startTime()), text)));
      table.addCell(contentCell(new Phrase(translate("print.row.buchbar"), remark)));
      for (int column = 2; column < COLUMNS.length; column++) {
        table.addCell(contentCell(new Phrase("")));
      }
      return;
    }
    table.addCell(contentCell(new Phrase(Formats.time(row.startTime()), boldText)));
    table.addCell(contentCell(new Phrase(emptyIfNull(row.schuelerName()), text)));
    table.addCell(contentCell(new Phrase(emptyIfNull(row.klasse()), text)));
    table.addCell(contentCell(new Phrase(emptyIfNull(row.fach()), text)));
    table.addCell(contentCell(new Phrase(emptyIfNull(row.elternName()), text)));
    // Sind die Angaben entfernt, steht statt der (ohnehin leeren) Notiz der Vermerk — wie am
    // Bildschirm.
    Phrase notiz =
        row.anonymisiertAm() != null
            ? new Phrase(
                translate("auswertung.row.angaben-entfernt", Formats.dateLong(row.anonymisiertAm())),
                remark)
            : new Phrase(emptyIfNull(row.notiz()), text);
    table.addCell(contentCell(notiz));
    table.addCell(contentCell(new Phrase("")));
  }

  private PdfPCell contentCell(Phrase content) {
    PdfPCell cell = cell(content);
    cell.setMinimumHeight(MIN_ROW_HEIGHT);
    return cell;
  }

  private static PdfPCell cell(Phrase content) {
    PdfPCell cell = new PdfPCell(content);
    cell.setPadding(4f);
    cell.setPaddingBottom(6f);
    cell.setUseAscender(true);
    cell.setBorderColor(LINE);
    cell.setBorderWidth(0.5f);
    cell.setVerticalAlignment(Element.ALIGN_TOP);
    return cell;
  }

  /** Zweiter Durchgang: Fußzeile mit Lehrkraft, Stand und „Seite x von y" auf jede Seite. */
  private byte[] addPageNumbers(byte[] raw, Sheet sheet, String asOf) {
    try {
      PdfReader reader = new PdfReader(raw);
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      PdfStamper stamper = new PdfStamper(reader, bytes);
      int pages = reader.getNumberOfPages();
      for (int page = 1; page <= pages; page++) {
        // Mit Drehung: Das Blatt liegt quer, die ungedrehte Breite wäre die des Hochformats.
        Rectangle format = reader.getPageSizeWithRotation(page);
        PdfContentByte overContent = stamper.getOverContent(page);
        ColumnText.showTextAligned(
            overContent,
            Element.ALIGN_LEFT,
            new Phrase(translate("print.footer.left", sheet.displayName(), asOf), smallText),
            MARGIN,
            MARGIN - 4f,
            0f);
        ColumnText.showTextAligned(
            overContent,
            Element.ALIGN_RIGHT,
            new Phrase(translate("print.footer.page", page, pages), smallText),
            format.getWidth() - MARGIN,
            MARGIN - 4f,
            0f);
      }
      stamper.close();
      reader.close();
      return bytes.toByteArray();
    } catch (IOException error) {
      throw new UncheckedIOException(error);
    }
  }

  private String translate(String key, Object... parameter) {
    return i18n.getTranslation(key, LOCALE, parameter);
  }

  private static String emptyIfNull(String value) {
    return value == null ? "" : value;
  }

  /**
   * Liberation Sans, eingebettet als Identity-H: Die Standard-Helvetica kann nur WinAnsi, und Namen
   * wie „Yılmaz" oder „Łukasz" kämen verstümmelt aufs Blatt.
   */
  private static BaseFont font(String path) {
    try {
      return BaseFont.createFont(path, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
    } catch (IOException error) {
      throw new UncheckedIOException(error);
    } catch (DocumentException error) {
      throw new IllegalStateException("Schrift nicht ladbar: " + path, error);
    }
  }
}
