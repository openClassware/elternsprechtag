package de.openclassware.elternsprechtag.sprechtag.application.port.out;

import de.openclassware.elternsprechtag.sprechtag.domain.LehrauftragId;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The look into the Schulorganisation — Stammdaten that this context reads and never writes. The
 * dependency is one-sided, and no SQL statement joins across this boundary (ADR 0003).
 *
 * <p>The adapter behind it calls the {@code port/in} of the Schulorganisation. It is the only place
 * of this context that knows the other one at all — what comes through here is text and an id, no
 * foreign aggregate.
 */
public interface Lehrauftraege {

  Optional<LehrauftragData> load(LehrauftragId id);

  /** All Lehraufträge of a Klasse, ascending by Fach name. Unknown Klasse: empty list. */
  List<LehrauftragData> forKlasse(UUID klasseId);

  /**
   * What this context needs of a Lehrauftrag — flat, without an object graph. First name and last
   * name are kept apart because the Auswertung sorts by last name.
   */
  record LehrauftragData(
      LehrauftragId id,
      LehrkraftId lehrkraft,
      String kuerzel,
      String firstName,
      String lastName,
      String klasse,
      String fach) {

    /** What the user interface calls the Lehrkraft. */
    public String displayName() {
      return firstName + " " + lastName;
    }
  }
}
