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
 * Renders the sheet of a Lehrkraft: A4 landscape, a header with Lehrkraft, Sprechtag, date,
 * location and as-of, below it all Slots chronologically and on the right an empty column for
 * handwriting.
 *
 * <p>Vergebene Slots carry the time of day in bold, buchbare the remark "frei" and otherwise empty
 * cells — room for a Familie that joins on the day itself.
 *
 * <p>"Seite x von y" comes into being in a second pass: the total is known only to whoever has
 * finished rendering. The footer names Lehrkraft and as-of as well, so that a loose second sheet
 * can still be assigned.
 *
 * <p>One instance renders all sheets of a ZIP — it holds only fonts and translations.
 */
final class TagesplanPdf {

  private static final Locale LOCALE = Locale.GERMANY;
  private static final float MARGIN = 36f;
  /** Around 1.2 cm — room for a handwritten line, even where the Notiz is empty. */
  private static final float MIN_ROW_HEIGHT = 34f;
  /** Time, Schüler, Klasse, Fach, Eltern, Notiz, handwriting — the handwriting gets a third. */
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
    // More margin at the bottom: the second pass puts the footer in there.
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
    // The header row repeats on every following page.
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
      // A buchbarer Slot is room for the Nachtragen on the day itself: time of day and remark, the
      // other cells stay empty — the grid guides the hand.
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
    // If the Angaben are entfernt, the remark stands there instead of the (empty anyway) Notiz — as
    // on the screen.
    Phrase notiz =
        row.anonymisiertAm() != null
            ? new Phrase(
                translate(
                    "auswertung.row.angaben-entfernt", Formats.dateLong(row.anonymisiertAm())),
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

  /** Second pass: footer with Lehrkraft, as-of and "Seite x von y" on every page. */
  private byte[] addPageNumbers(byte[] raw, Sheet sheet, String asOf) {
    try {
      PdfReader reader = new PdfReader(raw);
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      PdfStamper stamper = new PdfStamper(reader, bytes);
      int pages = reader.getNumberOfPages();
      for (int page = 1; page <= pages; page++) {
        // With rotation: the sheet lies landscape, the unrotated width would be that of portrait
        // format.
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
   * Liberation Sans, embedded as Identity-H: the standard Helvetica can only do WinAnsi, and names
   * like "Yılmaz" or "Łukasz" would reach the sheet mutilated.
   */
  private static BaseFont font(String path) {
    try {
      return BaseFont.createFont(path, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
    } catch (IOException error) {
      throw new UncheckedIOException(error);
    } catch (DocumentException error) {
      throw new IllegalStateException("Font not loadable: " + path, error);
    }
  }
}
