package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Optional;

/**
 * Das Anliegen, das genau einer Lehrkraft gilt — Freitext, höchstens {@value #MAX_CHARS} Zeichen.
 * Dieselbe Grenze zieht die Buchungsoberfläche und seit V2 auch die Spalte; sie steht hier, damit
 * sie nicht erst am INSERT auffällt.
 *
 * <p>Eine Notiz ist immer inhaltlich vorhanden: Leerraum ist keine Notiz, sondern keine — dafür
 * gibt es {@link #ofNullable(String)}.
 */
public record Notiz(String text) {

  public static final int MAX_CHARS = 500;

  public Notiz {
    if (text == null || text.isBlank()) {
      throw new IllegalArgumentException("Eine Notiz ohne Inhalt ist keine Notiz");
    }
    text = text.trim();
    if (text.length() > MAX_CHARS) {
      throw new IllegalArgumentException(
          "Die Notiz ist länger als " + MAX_CHARS + " Zeichen: " + text.length());
    }
  }

  /** Aus Rohtext von außen: leer oder {@code null} ergibt keine Notiz, nicht eine leere. */
  public static Optional<Notiz> ofNullable(String raw) {
    return raw == null || raw.isBlank() ? Optional.empty() : Optional.of(new Notiz(raw));
  }
}
