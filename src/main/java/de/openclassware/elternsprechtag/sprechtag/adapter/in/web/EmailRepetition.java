package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import java.util.Locale;

/**
 * Die zweite Eingabe „E-Mail-Adresse wiederholen" der beiden Buchungsstrecken (Issue #111) — Stufe
 * eins der Adressprüfung: Sie fängt den Buchstabendreher, den das Formatmuster durchlässt.
 *
 * <p>Beide Eingaben gelten als gleich, wenn sie nach Entfernen der Randleerzeichen ohne Unterschied
 * zwischen Groß- und Kleinschreibung übereinstimmen — ein Leerzeichen am Ende oder ein von der
 * Autokorrektur großgeschriebener Anfang ist kein Tippfehler. Gespeichert wird weiterhin die erste
 * Eingabe; der Server erfährt von der Wiederholung nichts.
 *
 * <p>Bewusst <b>Vaadin-frei</b> und ohne Zustand, damit die Regel ohne UI unit-testbar ist und
 * beide Ansichten dieselbe teilen.
 */
final class EmailRepetition {

  /** Wie die Wiederholung zur ersten Eingabe steht. */
  enum Match {
    /** Die Wiederholung ist noch leer. */
    EMPTY,
    /** Die Wiederholung ist ausgefüllt, weicht aber ab. */
    DIFFERENT,
    /** Beide Eingaben stimmen überein. */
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
