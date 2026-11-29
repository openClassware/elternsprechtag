package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import de.openclassware.elternsprechtag.sprechtag.domain.ZeitkonfliktException;
import java.util.List;
import java.util.UUID;

/**
 * Use case: the Organizer makes a Buchung later on in the name of a Familie that has none yet — to
 * the domain the same operation as the submit by the Eltern ({@link Buchen}), only started by
 * someone else.
 *
 * <p>A port of its own instead of a switch on the existing {@link Buchen}: both ways carry their
 * own preconditions. Concretely, the Anmeldeschluss will later hang on the Nachtragen — it closes
 * the Zugangs-Link, but leaves the Organizer route open until the Abschluss of the Sprechtag. With
 * a common port this Anmeldeschluss would need an exception; with separate ports it ends up in
 * exactly one place.
 */
public interface Nachtragen {

  /**
   * Commits the Nachtragen as N Buchungen — <b>all or nothing</b>, like {@link Buchen#buchen}: if
   * even one Slot is no longer to be had, the entire transaction rolls back, no domain event is
   * published and {@link TerminVergebenException} is thrown.
   *
   * <p>In addition, a Nachtragen at a Sprechtag that is not veröffentlicht is rejected — checked
   * here and not merely in the user interface, because the route is reachable by URL for every
   * Sprechtag status. Returns the number of gebuchte Termine.
   *
   * @throws TerminVergebenException if a selected Slot is no longer to be had.
   * @throws ZeitkonfliktException if two Wünsche of this Buchungsvorgang fall on the same time of
   *     day.
   * @throws SprechtagNotVeroeffentlichtException if the Sprechtag of the Wünsche is not
   *     veröffentlicht.
   */
  int nachtragen(NachtragenRequest request);

  /**
   * A single nachgetragener Termin: which Lehrauftrag (Klasse+Fach+Lehrkraft) at which Slot —
   * together with the Notiz meant for exactly this Lehrkraft. {@code notiz} may be {@code null}.
   */
  record NachtragenWunsch(UUID lehrauftragId, UUID terminId, String notiz) {}

  /**
   * A complete Nachtragen by the Organizer: Angaben about the Familie plus all selected Fach Slots.
   */
  record NachtragenRequest(
      String elternName,
      String schuelerName,
      String elternEmail,
      List<NachtragenWunsch> wuensche) {}
}
