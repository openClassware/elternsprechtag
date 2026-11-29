package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import java.util.UUID;

/**
 * Use case: veröffentlichen a Sprechtag — it becomes visible to the Eltern, its Rahmen freezes, and
 * the Termine come into being.
 */
public interface Veroeffentlichen {

  Result veroeffentlichen(UUID id);

  /**
   * How many Termine came into being in doing so. {@code 0} is no error, but worth a message: then
   * none of the selected Klassen has a Lehrauftrag, the Sprechtag is veröffentlicht and empty all
   * the same (`ABDECKUNG.md` line 94).
   *
   * <p>{@code anmeldungAlreadyBeendet} likewise: the Anmeldeschluss has already passed, Eltern
   * cannot make a Buchung through the link (Issue #122). It is veröffentlicht all the same — a
   * Sprechtag that is only filled through the Organizer route is a deliberate choice.
   */
  record Result(int createdTermine, boolean anmeldungAlreadyBeendet) {

    public boolean withoutTermine() {
      return createdTermine == 0;
    }
  }
}
