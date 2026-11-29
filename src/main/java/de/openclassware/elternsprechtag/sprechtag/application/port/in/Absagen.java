package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import java.util.UUID;

/**
 * Use case: absagen a veröffentlichter Sprechtag — the way that reaches the affected Eltern. The
 * dispatch hangs on the domain event raised in doing so and only runs after the commit.
 */
public interface Absagen {

  void absagen(UUID id);

  /**
   * How many Absagen would go out — active Buchungen, counted once per address and Schüler (ADR
   * 0007), because that is exactly how the dispatch sends too. Carries the confirmation dialog
   * before the Absagen: the Organizer should see for how many Schüler they are about to bother
   * Eltern.
   *
   * <p>The number comes from a read model and may be outdated. It is a display, no guarantee — whom
   * the Absage actually reaches is decided by the dispatch after the commit.
   */
  long countAffectedEmpfaenger(UUID id);
}
