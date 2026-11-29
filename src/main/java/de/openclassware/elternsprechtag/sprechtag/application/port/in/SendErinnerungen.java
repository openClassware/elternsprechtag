package de.openclassware.elternsprechtag.sprechtag.application.port.in;

/**
 * Use case: one run of the Erinnerung scheduler (Issue #107) — the first time-controlled operation
 * in the product. No button for the Organizer: the run is triggered exclusively by the daily {@code
 * @Scheduled} trigger, never by a user interface. The port exists all the same so that the trigger
 * — like every other caller — goes exclusively against a use case port.
 */
public interface SendErinnerungen {

  /**
   * Sends an Erinnerung to all Familien whose Buchung is due today — veröffentlichter Sprechtag,
   * lead time of the Erinnerung set, active Buchung, no Erinnerung yet. "Lapse instead of catching
   * up": a lead time whose day has already passed is not caught up on.
   *
   * @return how many Buchungen got an Erinnerung in this run
   */
  int sendErinnerungen();
}
