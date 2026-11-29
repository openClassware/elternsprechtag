package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import java.util.Locale;

/**
 * The second input "E-Mail-Adresse wiederholen" of the two Buchung routes (Issue #111) — stage one
 * of the address check: it catches the transposed letters the format pattern lets through.
 *
 * <p>Both inputs count as equal if they match after removing the surrounding spaces, ignoring upper
 * and lower case — a space at the end or a beginning capitalized by the autocorrection is no typing
 * error. The first input is still the one stored; the server learns nothing of the repetition.
 *
 * <p>Deliberately <b>Vaadin-free</b> and without state, so that the rule can be unit-tested without
 * UI and both views share the same one.
 */
final class EmailRepetition {

  /** How the repetition relates to the first input. */
  enum Match {
    /** The repetition is still empty. */
    EMPTY,
    /** The repetition is filled in but differs. */
    DIFFERENT,
    /** Both inputs match. */
    EQUAL
  }

  private EmailRepetition() {}

  static Match compare(String email, String repetition) {
    String repeated = normalized(repetition);
    if (repeated.isEmpty()) {
      return Match.EMPTY;
    }
    return repeated.equals(normalized(email)) ? Match.EQUAL : Match.DIFFERENT;
  }

  private static String normalized(String input) {
    return input == null ? "" : input.strip().toLowerCase(Locale.ROOT);
  }
}
