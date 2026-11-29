package de.openclassware.elternsprechtag.schulorganisation.domain;

/**
 * The one place for the check that all four Stammdaten aggregates share: a required field is
 * neither {@code null} nor empty nor just whitespace, and it is stored trimmed.
 *
 * <p>Trimmed, because Stammdaten will come from an import and its source says nothing about
 * whitespace at the edges — a Fach " Deutsch" and a Fach "Deutsch" are the same Fach, and the
 * uniqueness in the database should see it that way too.
 */
final class RequiredText {

  private RequiredText() {}

  static String require(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " is required");
    }
    return value.trim();
  }
}
