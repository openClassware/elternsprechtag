package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;

/**
 * How the Eltern reach the school — multi-line free text (contact person, telephone, office hours).
 * Required from the Entwurf on, not only at the Veröffentlichen: a Sprechtag without a Schulkontakt
 * is incomplete, whatever its status, and every "the Eltern turn to the school" of the other
 * processes (Absage, request for a change) would lead nowhere.
 *
 * <p>With free text, all there is to check is inevitably only "not empty". The value is stored
 * trimmed, so that the mail template can insert it unseen.
 */
public record Schulkontakt(String text) {

  public Schulkontakt {
    Objects.requireNonNull(text, "text");
    text = text.trim();
    if (text.isEmpty()) {
      throw new IllegalArgumentException("A Sprechtag without a Schulkontakt is incomplete");
    }
  }

  public static Schulkontakt of(String text) {
    return new Schulkontakt(text);
  }
}
