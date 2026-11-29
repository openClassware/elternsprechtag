package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * The lifecycle of a Sprechtag. The allowed transitions stand here <b>once</b> and are enforced by
 * the aggregate — before, only an enum method knew them, and a second write path ("Speichern" with
 * a target status) went past it (`ABDECKUNG.md` line 93).
 *
 * <p>The way back {@code VEROEFFENTLICHT -> ENTWURF} is allowed, but only as long as nobody has
 * made a Buchung; that is decided by the aggregate, not by this table (`ABDECKUNG.md` lines 91–92).
 *
 * <p>The table is the whole lifecycle, not the menu of the Organizer: {@code ABGESCHLOSSEN} is only
 * reached by the daily job. What the Organizer can select themselves is said by {@link
 * #selectableTransitions()}.
 */
public enum SprechtagStatus {
  ENTWURF,
  VEROEFFENTLICHT,
  ABGESAGT,
  ABGESCHLOSSEN;

  /** Allowed next statuses for this status. Final states return an empty set. */
  public Set<SprechtagStatus> allowedTransitions() {
    return switch (this) {
      case ENTWURF -> EnumSet.of(VEROEFFENTLICHT);
      case VEROEFFENTLICHT -> EnumSet.of(ABGESCHLOSSEN, ABGESAGT, ENTWURF);
      case ABGESAGT, ABGESCHLOSSEN -> EnumSet.noneOf(SprechtagStatus.class);
    };
  }

  /**
   * The allowed next statuses the Organizer can select by hand — all except {@link #ABGESCHLOSSEN}.
   * The Abschluss is established by the daily job as soon as the end time has passed (#166).
   */
  public Set<SprechtagStatus> selectableTransitions() {
    Set<SprechtagStatus> targets = EnumSet.noneOf(SprechtagStatus.class);
    targets.addAll(allowedTransitions());
    targets.remove(ABGESCHLOSSEN);
    return targets;
  }

  /** Abgesagt and abgeschlossen are final: from here on nothing changes any more. */
  public boolean isFinalState() {
    return allowedTransitions().isEmpty();
  }
}
