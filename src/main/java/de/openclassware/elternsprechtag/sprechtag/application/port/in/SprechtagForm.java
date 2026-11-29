package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import de.openclassware.elternsprechtag.sprechtag.domain.Anmeldefrist;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Was der Organizer an einem Sprechtag eingibt — die gemeinsame Form von {@link CreateSprechtag} und
 * {@link EditSprechtag}.
 *
 * <p>Als einziger Typ dieser Schicht <b>veränderlich</b>, mit Gettern, Settern und
 * No-Args-Konstruktor: Der Vaadin-{@code Binder} schreibt Feld für Feld hinein und liest Feld für
 * Feld heraus. Ein Record ginge dafür nicht.
 *
 * <p>Die Werte sind hier noch roh — {@link String}, {@link LocalTime}, {@link UUID}. Ob sie eine
 * gültige Zeitstruktur ergeben, entscheidet die Domäne, nicht dieses Formular; deshalb darf hier
 * auch alles {@code null} sein, was der Benutzer noch nicht ausgefüllt hat.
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
   * Nur Ausgabe: das Token eines gespeicherten Sprechtags, damit die Oberfläche den Link zeigen
   * kann. Bei einem neuen Formular {@code null} — das Token entsteht erst mit dem Entwurf, und beim
   * Zurückschreiben liest es niemand (#117).
   */
  private String accessToken;

  private Set<UUID> klasseIds = new LinkedHashSet<>();
  private ErinnerungLeadTime erinnerungLeadTime = ErinnerungLeadTime.KEINE;

  /** Tage vor dem Sprechtag, bis zu denen Eltern buchen können; vorbelegt mit dem Vortag. */
  private Integer anmeldefristDays = Anmeldefrist.DEFAULT.daysBefore();

  /**
   * Ob Datum, Zeitfenster, Slot-Dauer und Klassen schon festliegen. Kein Eingabewert, sondern die
   * Antwort des Aggregats auf die Frage, die die Oberfläche stellen muss: Darf sie diese Felder
   * überhaupt noch anbieten?
   *
   * <p>Ohne sie bliebe nur die Weigerung <em>nach</em> dem Absenden — der Organizer verlöre dabei
   * auch seine erlaubten Textänderungen, weil die Transaktion als Ganzes zurückrollt.
   * `ABDECKUNG.md` Z. 87 verlangt „gesperrt", nicht „abgewiesen".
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
