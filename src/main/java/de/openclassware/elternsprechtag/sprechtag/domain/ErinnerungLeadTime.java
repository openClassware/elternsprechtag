package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDate;
import java.util.Arrays;

/**
 * The lead time with which Eltern get an Erinnerung before their Termin — fixed options instead of
 * a free date, so that a time for the Erinnerung after the Sprechtag cannot arise in the first
 * place (Issue #106). The time of day of the dispatch is in the option, not in a second field.
 *
 * <p>Is not part of the Rahmen ({@link Sprechtag#defineRahmen}): the lead time moves no Termin and
 * makes no Buchung invalid, therefore it stays changeable after the Veröffentlichen (ADR 0006). A
 * change only takes effect from the next run of the Erinnerung scheduler (#107).
 */
public enum ErinnerungLeadTime {
  KEINE(0),
  EIN_TAG(1),
  ZWEI_TAGE(2),
  DREI_TAGE(3);

  private final int daysBefore;

  ErinnerungLeadTime(int daysBefore) {
    this.daysBefore = daysBefore;
  }

  /** Whether there is an option for this distance — for the form validation. */
  public static boolean isAllowed(int daysBefore) {
    return Arrays.stream(values()).anyMatch(leadTime -> leadTime.daysBefore == daysBefore);
  }

  /**
   * The option for a distance in days — the form offers it as a number, the selection stays fixed
   * all the same.
   *
   * @throws IllegalArgumentException if there is no option for this distance
   */
  public static ErinnerungLeadTime ofDays(int daysBefore) {
    return Arrays.stream(values())
        .filter(leadTime -> leadTime.daysBefore == daysBefore)
        .findFirst()
        .orElseThrow(
            () ->
                new IllegalArgumentException(
                    "No Erinnerung option for " + daysBefore + " days before"));
  }

  /** The largest selectable distance. */
  public static int maxDays() {
    return Arrays.stream(values()).mapToInt(ErinnerungLeadTime::daysBefore).max().orElseThrow();
  }

  /** How many days before the Termin the Erinnerung runs; {@code 0} means: no Erinnerung. */
  public int daysBefore() {
    return daysBefore;
  }

  /**
   * Whether the Erinnerung scheduler should run on exactly this day — "lapse instead of catching
   * up" (Issue #107): a missed run does not catch up on the dispatch the following day, because an
   * Erinnerung on the morning of the Sprechtag no longer helps anyone. {@code KEINE} is never due.
   */
  public boolean isDueOn(LocalDate sprechtagDate, LocalDate today) {
    return daysBefore > 0 && sprechtagDate.minusDays(daysBefore).isEqual(today);
  }
}
