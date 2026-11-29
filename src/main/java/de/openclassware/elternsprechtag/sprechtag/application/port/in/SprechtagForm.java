package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.Anmeldefrist;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * What the Organizer enters for a Sprechtag — the common form of {@link CreateSprechtag} and {@link
 * EditSprechtag}.
 *
 * <p>As the only type of this layer <b>mutable</b>, with getters, setters and a no-args
 * constructor: the Vaadin {@code Binder} writes into it field by field and reads out of it field by
 * field. A record would not work for that.
 *
 * <p>The values are still raw here — {@link String}, {@link LocalTime}, {@link UUID}. Whether they
 * result in a valid Rahmen is decided by the domain, not by this form; therefore everything the
 * user has not filled in yet may also be {@code null} here.
 */
public class SprechtagForm {

  private String title;
  private String location;
  private String description;
  private String schulkontakt;
  private LocalDate date;
  private LocalTime start;
  private LocalTime end;
  private Integer slotInMinutes = 15;

  /**
   * Output only: the token of a saved Sprechtag so that the user interface can show the link. In a
   * new form {@code null} — the token only comes into being with the Entwurf, and when writing back
   * nobody reads it (#117).
   */
  private String accessToken;

  private Set<UUID> klasseIds = new LinkedHashSet<>();
  private ErinnerungLeadTime erinnerungLeadTime = ErinnerungLeadTime.KEINE;

  /** Days before the Sprechtag up to which Eltern can make a Buchung; preset to the day before. */
  private Integer anmeldefristDays = Anmeldefrist.DEFAULT.daysBefore();

  /**
   * Whether date, Zeitfenster, Slotdauer and Klassen are already fixed. No input value, but the
   * answer of the aggregate to the question the user interface has to ask: may it still offer these
   * fields at all?
   *
   * <p>Without it only the refusal <em>after</em> submitting would remain — the Organizer would
   * thereby also lose their permitted text changes, because the transaction rolls back as a whole.
   * `ABDECKUNG.md` line 87 demands "gesperrt", not "abgewiesen".
   */
  private boolean rahmenFrozen;

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getLocation() {
    return location;
  }

  public void setLocation(String location) {
    this.location = location;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public String getSchulkontakt() {
    return schulkontakt;
  }

  public void setSchulkontakt(String schulkontakt) {
    this.schulkontakt = schulkontakt;
  }

  public LocalDate getDate() {
    return date;
  }

  public void setDate(LocalDate date) {
    this.date = date;
  }

  public LocalTime getStart() {
    return start;
  }

  public void setStart(LocalTime start) {
    this.start = start;
  }

  public LocalTime getEnd() {
    return end;
  }

  public void setEnd(LocalTime end) {
    this.end = end;
  }

  public Integer getSlotInMinutes() {
    return slotInMinutes;
  }

  public void setSlotInMinutes(Integer slotInMinutes) {
    this.slotInMinutes = slotInMinutes;
  }

  public String getAccessToken() {
    return accessToken;
  }

  public void setAccessToken(String accessToken) {
    this.accessToken = accessToken;
  }

  public Set<UUID> getKlasseIds() {
    return klasseIds;
  }

  public void setKlasseIds(Set<UUID> klasseIds) {
    this.klasseIds = klasseIds == null ? new LinkedHashSet<>() : new LinkedHashSet<>(klasseIds);
  }

  public ErinnerungLeadTime getErinnerungLeadTime() {
    return erinnerungLeadTime;
  }

  public void setErinnerungLeadTime(ErinnerungLeadTime erinnerungLeadTime) {
    this.erinnerungLeadTime =
        erinnerungLeadTime == null ? ErinnerungLeadTime.KEINE : erinnerungLeadTime;
  }

  public Integer getAnmeldefristDays() {
    return anmeldefristDays;
  }

  public void setAnmeldefristDays(Integer anmeldefristDays) {
    this.anmeldefristDays = anmeldefristDays;
  }

  public boolean isRahmenFrozen() {
    return rahmenFrozen;
  }

  public void setRahmenFrozen(boolean rahmenFrozen) {
    this.rahmenFrozen = rahmenFrozen;
  }
}
