package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.SelectKlassen.KlasseOption;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Use case: the Eltern's look at a Sprechtag, unlocked with the Access-Token from their link. There
 * are deliberately no Eltern accounts — this token is the whole access check.
 */
public interface OpenZugangsLink {

  /** Empty Optional if no Sprechtag belongs to this token. */
  Optional<PublicSprechtag> open(String accessToken);

  /**
   * What the Zugangs-Link shows today.
   *
   * <p>An enum and not several questions as booleans: "Anmeldung beendet" (Issue #123) and "vorbei"
   * (#131) would be mutually exclusive flags whose order the presenter would have to know. The
   * Zugangsstand deliberately lies in the port and not in the domain — it is the view of the
   * Eltern, no status of the Sprechtag. {@link #VORBEI} follows solely the status abgeschlossen,
   * not the clock: until the daily job sets it abgeschlossen, the Anmeldung is beendet. To Eltern
   * an Entwurf is simply {@link #NICHT_VERFUEGBAR}.
   */
  enum Zugangsstand {
    BUCHBAR,
    ANMELDUNG_BEENDET,
    VORBEI,
    ABGESAGT,
    NICHT_VERFUEGBAR
  }

  /**
   * What the Eltern view shows. {@code schulkontakt} is the way to the school, as text.
   *
   * <p>The Anmeldeschluss comes as the last day for a Buchung (Issue #177): from an Anmeldefrist of
   * one day on, it counts in full, with {@code anmeldungUntilStart} only until the {@code start}.
   * It is calculated in the domain — the view derives nothing back from a point in time.
   */
  record PublicSprechtag(
      UUID id,
      String title,
      LocalDate date,
      LocalTime start,
      LocalTime end,
      String location,
      String description,
      int slotInMinutes,
      Zugangsstand zugangsstand,
      String schulkontakt,
      LocalDate lastBuchungDay,
      boolean anmeldungUntilStart,
      List<KlasseOption> klassen) {}
}
