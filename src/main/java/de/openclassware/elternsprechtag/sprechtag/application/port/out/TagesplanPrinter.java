package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.PrintTagesplan.PrintedFile;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Outbound port: renders Tagespläne as files (Issue #120). Behind it lies the PDF library — the
 * application only knows sheets and bytes.
 *
 * <p>The file names come into being here too, not in the use case: they carry translated words, and
 * the translations are a matter of the adapters.
 */
public interface TagesplanPrinter {

  /**
   * A ZIP with one PDF per sheet. {@code asOf} stands in the header of every sheet and at the front
   * of the name.
   */
  PrintedFile printBundle(Header header, List<Sheet> sheets, LocalDateTime asOf);

  /**
   * What of the Sprechtag belongs on every sheet. {@code location} may be {@code null}; {@code
   * anonymisiertAm} is the day of the Anonymisierung run or {@code null} — if set, a remark on the
   * sheet explains the placeholders, like the notice in the Auswertung.
   */
  record Header(String title, LocalDate date, String location, LocalDate anonymisiertAm) {}

  /** The sheet of a Lehrkraft: their Slots chronologically. {@code kuerzel} may be missing. */
  record Sheet(String kuerzel, String displayName, List<Row> rows) {}

  /**
   * A Slot. If it is buchbar, all Angaben about the Familie are {@code null}. {@code
   * anonymisiertAm} is the day on which the Angaben of this Familie were dropped — only set as long
   * as the whole Sprechtag is not anonymisiert anyway. There is no e-mail address here: the sheet
   * stays lying in the classroom.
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
