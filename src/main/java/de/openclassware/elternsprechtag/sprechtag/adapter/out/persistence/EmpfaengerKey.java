package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

/**
 * Who gets a Benachrichtigung, in SQL: per address and Schüler (ADR 0007). Every counting and
 * grouping "per Empfänger" of the read side builds on these columns of the Buchung (alias {@code
 * b}) — written once so that a later notion of Familie or Buchungsvorgang replaces it here and not
 * in scattered places.
 */
final class EmpfaengerKey {

  /** The columns of the key — for {@code group by} and {@code count(distinct (...))}. */
  static final String COLUMNS = "b.eltern_email, b.schueler_name, b.klasse_name";

  /** The key as one text, for readers who only compare it and never take it apart. */
  static final String AS_TEXT = "json_build_array(" + COLUMNS + ")::text";

  private EmpfaengerKey() {}
}
