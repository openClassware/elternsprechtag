package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDate;
import java.util.Arrays;

/**
 * Der Vorlauf, mit dem Eltern vor ihrem gebuchten Termin erinnert werden — feste Optionen statt
 * einer freien Datumsangabe, damit ein Erinnerungszeitpunkt nach dem Sprechtag gar nicht erst
 * entstehen kann (Issue #106). Die Uhrzeit des Versands steckt in der Option, nicht in einem
 * zweiten Feld.
 *
 * <p>Ist nicht Teil der Zeitstruktur ({@link Sprechtag#defineRahmen}): Der Vorlauf
 * verschiebt keinen Termin und macht keine Buchung ungültig, deshalb bleibt er auch nach dem
 * Veröffentlichen änderbar (ADR 0006). Eine Änderung wirkt erst ab dem nächsten Lauf des
 * Erinnerungs-Schedulers (#107).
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

  /** Ob es zu diesem Abstand eine Option gibt — für die Formularvalidierung. */
  public static boolean isAllowed(int daysBefore) {
    return Arrays.stream(values()).anyMatch(leadTime -> leadTime.daysBefore == daysBefore);
  }

  /**
   * Die Option zu einem Abstand in Tagen — das Formular bietet sie als Zahl an, die Auswahl bleibt
   * trotzdem fest.
   *
   * @throws IllegalArgumentException wenn es zu diesem Abstand keine Option gibt
   */
  public static ErinnerungLeadTime ofDays(int daysBefore) {
    return Arrays.stream(values())
        .filter(leadTime -> leadTime.daysBefore == daysBefore)
        .findFirst()
        .orElseThrow(
            () ->
                new IllegalArgumentException(
                    "Keine Erinnerungsoption für " + daysBefore + " Tage vorher"));
  }

  /** Der größte wählbare Abstand. */
  public static int maxDays() {
    return Arrays.stream(values()).mapToInt(ErinnerungLeadTime::daysBefore).max().orElseThrow();
  }

  /** Wie viele Tage vor dem Termin die Erinnerung läuft; {@code 0} heißt: keine Erinnerung. */
  public int daysBefore() {
    return daysBefore;
  }

  /**
   * Ob der Erinnerungs-Scheduler an genau diesem Tag laufen soll — „verfallen statt nachholen"
   * (Issue #107): Ein verpasster Lauf holt den Versand am Folgetag nicht nach, weil eine Erinnerung
   * am Sprechtagmorgen niemandem mehr hilft. {@code KEINE} ist nie fällig.
   */
  public boolean isDueOn(LocalDate sprechtagDate, LocalDate today) {
    return daysBefore > 0 && sprechtagDate.minusDays(daysBefore).isEqual(today);
  }
}
