package de.openclassware.elternsprechtag.sprechtag.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Wie viele Tage vor dem Sprechtag die Anmeldung über den Elternlink schließt (Issue #122) — der
 * gespeicherte Abstand, aus dem sich der <b>Anmeldeschluss</b> erst errechnet.
 *
 * <p>Relativ statt als festes Datum, damit eine duplizierte Kopie nie „tot geboren" ist: Sie
 * übernimmt den Abstand, und der passt zu jedem Datum, auf das der Organizer sie danach setzt.
 *
 * <p>0 heißt „bis zum Beginn des Sprechtags" (Issue #118) — nicht bis Mitternacht, sonst stünden am
 * Tag selbst Slots zur Wahl, die schon begonnen haben. Ab 1 zählt der letzte Buchungstag ganz.
 * Mehr als 28 Tage gibt es nicht — die Grenze fängt den Tippfehler ab (40 statt 4), der die
 * Anmeldung sonst unbemerkt wochenlang vorher schlösse. Dass der Anmeldeschluss nie nach dem
 * Beginn liegt, folgt schon aus der Untergrenze.
 *
 * <p>Ist nicht Teil der Zeitstruktur ({@link Sprechtag#defineRahmen}): Die Frist erzeugt
 * keinen Termin und macht keine Buchung ungültig, deshalb bleibt sie wie der {@link
 * ErinnerungLeadTime} auch nach dem Veröffentlichen änderbar.
 */
public record Anmeldefrist(int daysBefore) {

  public static final int MAX_DAYS = 28;

  /** Der Vortag — was jeder neue Sprechtag vorgeschlagen bekommt. */
  public static final Anmeldefrist DEFAULT = new Anmeldefrist(1);

  public Anmeldefrist {
    if (!isAllowed(daysBefore)) {
      throw new IllegalArgumentException(
          "Die Anmeldefrist liegt zwischen 0 und " + MAX_DAYS + " Tagen: " + daysBefore);
    }
  }

  /** Ob sich aus diesem Wert eine Anmeldefrist bilden lässt — für die Formularvalidierung. */
  public static boolean isAllowed(int daysBefore) {
    return daysBefore >= 0 && daysBefore <= MAX_DAYS;
  }

  public static Anmeldefrist ofDays(int daysBefore) {
    return new Anmeldefrist(daysBefore);
  }

  /**
   * Der Zeitpunkt, ab dem der Elternlink keine Buchung mehr annimmt — <b>ausschließlich</b>: Wer
   * davor abschickt, bucht noch. Als eine Regel: mit dem Beginn des Sprechtags, spätestens aber am
   * Ende des Tages {@code tageVorher} Tage vorher. Bei 0 greift der Beginn, sonst die Mitternacht
   * nach dem {@link #lastDayFor letzten Buchungstag}.
   */
  public LocalDateTime anmeldeschlussFor(LocalDate sprechtagDate, LocalTime sprechtagStart) {
    if (closesAtStart()) {
      return sprechtagDate.atTime(sprechtagStart);
    }
    return lastDayFor(sprechtagDate).plusDays(1).atStartOfDay();
  }

  /**
   * Ob die Anmeldung mit dem Beginn des Sprechtags schließt statt zum Tageswechsel — dann nennt die
   * Anzeige eine Uhrzeit, sonst nur den letzten Tag.
   */
  public boolean closesAtStart() {
    return daysBefore == 0;
  }

  /** Der letzte Tag, an dem Eltern buchen können — ganz, bei 0 nur bis zum Beginn. */
  public LocalDate lastDayFor(LocalDate sprechtagDate) {
    return sprechtagDate.minusDays(daysBefore);
  }
}
