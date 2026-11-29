package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import java.util.Optional;
import java.util.UUID;

/**
 * Use case: the Tagespläne of the Lehrkräfte as a file — the substitute for an access of their own
 * for Lehrkräfte (Issue #120, {@code ABDECKUNG.md} Phase 5). The sending is taken over by the
 * Organizer outside the app.
 *
 * <p>What is printed is <b>the complete day of every Lehrkraft</b>, fresh from the database and
 * independent of how the Auswertung happens to be filtered: all offered Slots chronologically,
 * vergebene with the Familie, buchbare as room for the Nachtragen on the day itself. Stornierte
 * Buchungen and entfallene Slots do not stand on it — the sheet shows who is coming.
 *
 * <p>The as-of time in the header is set by the use case: it is the point in time of the export. It
 * makes the age of the sheet visible and thereby carries "changes after printing reach the
 * Lehrkraft" as {@code darf fehlen}.
 */
public interface PrintTagesplan {

  /**
   * A ZIP with one PDF per Lehrkraft involved, including one without a Buchung: every Lehrkraft
   * should get their own document. Empty if the Sprechtag does not exist.
   */
  Optional<PrintedFile> printTagesplaene(UUID sprechtagId);

  /** The finished file together with name and media type, ready for download. */
  record PrintedFile(String name, String mediaType, byte[] content) {}
}
