package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import java.util.UUID;

/**
 * Use Case: einen Sprechtag veröffentlichen — er wird für die Eltern sichtbar, seine Zeitstruktur
 * friert ein, und die Termine entstehen.
 */
public interface Veroeffentlichen {

  Result veroeffentlichen(UUID id);

  /**
   * Wie viele Termine dabei entstanden sind. {@code 0} ist kein Fehler, aber eine Meldung wert: Dann
   * hat keine der gewählten Klassen einen Lehrauftrag, der Sprechtag ist veröffentlicht und
   * trotzdem leer (`ABDECKUNG.md` Z. 94).
   *
   * <p>{@code anmeldungBereitsBeendet} ebenso: Der Anmeldeschluss ist schon vorbei, Eltern können
   * über den Link nicht buchen (Issue #122). Veröffentlicht wird trotzdem — ein Sprechtag, der nur
   * über die Organizer-Strecke gefüllt wird, ist eine bewusste Wahl.
   */
  record Result(int createdTermine, boolean anmeldungAlreadyBeendet) {

    public boolean withoutTermine() {
      return createdTermine == 0;
    }
  }
}
