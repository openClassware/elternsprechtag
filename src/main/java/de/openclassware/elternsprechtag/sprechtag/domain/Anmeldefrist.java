package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * How many days before the Sprechtag the Anmeldung through the Zugangs-Link closes (Issue #122) —
 * the stored distance from which the <b>Anmeldeschluss</b> is only calculated.
 *
 * <p>Relative instead of a fixed date, so that a duplicated copy is never "dead on arrival": it
 * takes over the distance, and that fits any date the Organizer sets it to afterwards.
 *
 * <p>0 means "until the start of the Sprechtag" (Issue #118) — not until midnight, otherwise Slots
 * that have already started would be selectable on the day itself. From 1 on, the last day for a
 * Buchung counts in full. There are no more than 28 days — the limit catches the typing error (40
 * instead of 4) that would otherwise close the Anmeldung weeks too early without anyone noticing.
 * That the Anmeldeschluss never lies after the start already follows from the lower limit.
 *
 * <p>Is not part of the Rahmen ({@link Sprechtag#defineRahmen}): the Anmeldefrist creates no Termin
 * and makes no Buchung invalid, therefore it stays changeable after the Veröffentlichen, like the
 * {@link ErinnerungLeadTime}.
 */
public record Anmeldefrist(int daysBefore) {

  public static final int MAX_DAYS = 28;

  /** The day before — what every new Sprechtag is offered. */
  public static final Anmeldefrist DEFAULT = new Anmeldefrist(1);

  public Anmeldefrist {
    if (!isAllowed(daysBefore)) {
      throw new IllegalArgumentException(
          "The Anmeldefrist lies between 0 and " + MAX_DAYS + " days: " + daysBefore);
    }
  }

  /** Whether an Anmeldefrist can be formed from this value — for the form validation. */
  public static boolean isAllowed(int daysBefore) {
    return daysBefore >= 0 && daysBefore <= MAX_DAYS;
  }

  public static Anmeldefrist ofDays(int daysBefore) {
    return new Anmeldefrist(daysBefore);
  }

  /**
   * The point in time from which the Zugangs-Link no longer accepts a Buchung — <b>exclusive</b>:
   * whoever submits before it still gets a Buchung. As one rule: with the start of the Sprechtag,
   * but at the latest at the end of the day {@code daysBefore} days before. At 0 the start applies,
   * otherwise the midnight after the {@link #lastDayFor last day for a Buchung}.
   */
  public LocalDateTime anmeldeschlussFor(LocalDate sprechtagDate, LocalTime sprechtagStart) {
    if (closesAtStart()) {
      return sprechtagDate.atTime(sprechtagStart);
    }
    return lastDayFor(sprechtagDate).plusDays(1).atStartOfDay();
  }

  /**
   * Whether the Anmeldung closes with the start of the Sprechtag instead of at the turn of the day
   * — then the display names a time of day, otherwise only the last day.
   */
  public boolean closesAtStart() {
    return daysBefore == 0;
  }

  /** The last day on which Eltern can make a Buchung — in full, at 0 only until the start. */
  public LocalDate lastDayFor(LocalDate sprechtagDate) {
    return sprechtagDate.minusDays(daysBefore);
  }
}
