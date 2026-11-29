package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * How long a single conversation takes, in minutes. Must be positive — a duration of zero minutes
 * would let the Slot calculation run endlessly, a negative one even more so.
 *
 * <p>That the user interface must not leave the field empty (`ABDECKUNG.md` line 95) is the same
 * rule in another place: here {@code null} fails at the latest when the value is created.
 */
public record Slotdauer(int minutes) {

  public Slotdauer {
    if (minutes <= 0) {
      throw new IllegalArgumentException("The Slotdauer must be positive: " + minutes);
    }
  }

  public static Slotdauer ofMinutes(int minutes) {
    return new Slotdauer(minutes);
  }
}
