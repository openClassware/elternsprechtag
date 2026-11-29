package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Optional;

/**
 * The concern meant for exactly one Lehrkraft — free text, at most {@value #MAX_CHARS} characters.
 * The Buchung user interface draws the same limit, and since V2 the column as well; it stands here
 * so that it does not only show at the INSERT.
 *
 * <p>A Notiz always has content: blank space is not a Notiz but none — that is what {@link
 * #ofNullable(String)} is for.
 */
public record Notiz(String text) {

  public static final int MAX_CHARS = 500;

  public Notiz {
    if (text == null || text.isBlank()) {
      throw new IllegalArgumentException("A Notiz without content is not a Notiz");
    }
    text = text.trim();
    if (text.length() > MAX_CHARS) {
      throw new IllegalArgumentException(
          "The Notiz is longer than " + MAX_CHARS + " characters: " + text.length());
    }
  }

  /** From raw text from outside: empty or {@code null} yields no Notiz, not an empty one. */
  public static Optional<Notiz> ofNullable(String raw) {
    return raw == null || raw.isBlank() ? Optional.empty() : Optional.of(new Notiz(raw));
  }
}
