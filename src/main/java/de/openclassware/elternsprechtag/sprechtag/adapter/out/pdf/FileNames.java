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
 * The names of the printed files: first the as-of of the export, then the Sprechtag, then the
 * Lehrkraft — {@code 2026-10-02_1437_Herbstsprechtag_KRA.pdf} in the ZIP {@code
 * 2026-10-02_1437_Herbstsprechtag_Tagesplaene.zip}. The as-of in front sorts several exports by
 * version and prevents a new download from overwriting an old one; the Sprechtag is recognized by
 * the title. The time of day stands without a colon, which Windows does not accept in a name.
 *
 * <p>The Lehrkraft stands in the name as Kürzel — the identifier a school knows. If it is missing
 * (a Lehrkraft only known from a Buchung any more), their name stands there instead.
 *
 * <p>Title and name are shortened to {@value #MAX_LENGTH} characters each. That is not cosmetic:
 * the Windows Explorer unpacks into a folder with the name of the ZIP, so the title stands in the
 * path twice — unshortened (up to 255 characters) that would break the 260 characters of MAX_PATH,
 * and the unpacking would abort or silently leave out files. The full text stands in the header of
 * the sheet anyway.
 *
 * <p>Umlauts stay, the ZIP writes UTF-8. Replaced is what a file system does not accept, plus
 * whitespace and comma — "Müller, Anna" becomes {@code Müller-Anna}.
 */
final class FileNames {

  static final int MAX_LENGTH = 40;

  /** Not a display format but a part of a name — therefore not in {@code Formats}. */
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
   * Appends {@code -2}, {@code -3} … if the name is already taken in the ZIP — two Lehrkräfte with
   * the same Kürzel would otherwise make the building of the ZIP abort with a {@code ZipException}.
   */
  static String unique(String name, Set<String> taken) {
    String candidate = name;
    int dot = name.lastIndexOf('.');
    for (int number = 2; !taken.add(candidate); number++) {
      candidate = name.substring(0, dot) + "-" + number + name.substring(dot);
    }
    return candidate;
  }

  /**
   * Replaces what is disallowed by {@code -} and shortens to the maximum length — in characters,
   * not bytes.
   */
  static String sanitized(String text) {
    if (text == null) {
      return "";
    }
    String replaced =
        REPEATED.matcher(DISALLOWED.matcher(text.strip()).replaceAll("-")).replaceAll("-");
    if (replaced.codePointCount(0, replaced.length()) > MAX_LENGTH) {
      replaced = replaced.substring(0, replaced.offsetByCodePoints(0, MAX_LENGTH));
    }
    // Windows does not tolerate a dot at the end of a name; hyphens at the edges are just noise.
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
