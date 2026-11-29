package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * Who made the Buchung: parent, Schüler and the contact e-mail. The Buchung keeps these Angaben
 * itself — there is deliberately no Eltern entity, and an import must never overwrite them (ADR
 * 0003).
 *
 * <p>The e-mail is required: the Absage-Benachrichtigung (ADR 0001) and the Buchungsbestätigung
 * (ADR 0002) hang on it. Only "not empty" is checked — a syntax check belongs to the user
 * interface, not to the aggregate.
 */
public record Familie(String elternName, String schuelerName, String email) {

  public Familie {
    elternName = required(elternName, "elternName");
    schuelerName = required(schuelerName, "schuelerName");
    email = required(email, "email");
  }

  private static String required(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " is required");
    }
    return value.trim();
  }
}
