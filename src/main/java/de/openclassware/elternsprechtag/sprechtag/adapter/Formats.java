package de.openclassware.elternsprechtag.sprechtag.adapter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.util.Locale;

/**
 * Central date and time formatting for the user interface, localized to German. The only place for
 * display formatters — do not duplicate them inline (see ARCHITECTURE.md, section i18n).
 */
public final class Formats {

  private Formats() {}

  private static final Locale LOCALE = Locale.GERMANY;
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
  private static final DateTimeFormatter DATE_LONG =
      DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(LOCALE);
  private static final DateTimeFormatter DATE_SHORT = DateTimeFormatter.ofPattern("dd.MM.yyyy", LOCALE);
  private static final DateTimeFormatter DATE_TIME_SHORT =
      DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm", LOCALE);
  private static final DateTimeFormatter WEEKDAY_DATE_SHORT =
      DateTimeFormatter.ofPattern("EEE, dd.MM.", LOCALE);

  /** Time of day as {@code HH:mm}. */
  public static String time(LocalTime time) {
    return time.format(TIME);
  }

  /** Long date, e.g. "20. Juli 2026". */
  public static String dateLong(LocalDate date) {
    return date.format(DATE_LONG);
  }

  /** Numeric date without time, e.g. "05.12.2026". */
  public static String dateShort(LocalDate date) {
    return date.format(DATE_SHORT);
  }

  /** Date and time, e.g. "02.10.2026, 14:37" — the as-of on a printed sheet. */
  public static String dateTimeShort(LocalDateTime dateTime) {
    return dateTime.format(DATE_TIME_SHORT);
  }

  /** Short date with the day of the week, e.g. "Mo., 20.07.". */
  public static String weekdayDateShort(LocalDate date) {
    return date.format(WEEKDAY_DATE_SHORT);
  }

  /** Short name of the month, e.g. "Jul.". */
  public static String monthShort(LocalDate date) {
    return date.getMonth().getDisplayName(TextStyle.SHORT, LOCALE);
  }
}
