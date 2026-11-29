package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.SprechtagForm;
import de.openclassware.elternsprechtag.sprechtag.domain.Anmeldefrist;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import de.openclassware.elternsprechtag.sprechtag.domain.KlasseId;
import de.openclassware.elternsprechtag.sprechtag.domain.Schulkontakt;
import de.openclassware.elternsprechtag.sprechtag.domain.Slotdauer;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.domain.Zeitfenster;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Übersetzt zwischen dem rohen {@link SprechtagForm} der Oberfläche und den Werten der Domäne.
 *
 * <p>Hier liegt die Grenze, an der aus „irgendein {@code Integer}" eine {@link Slotdauer} wird — und
 * damit die Stelle, an der eine leere Eingabe scheitert statt später als
 * {@code NullPointerException} aufzutauchen (`ABDECKUNG.md` Z. 95). Die Meldungen sind Fallback für
 * den Weg an der Formularvalidierung vorbei; im Regelfall fängt der Binder diese Fälle ab.
 */
final class FormValues {

  private FormValues() {}

  static LocalDate date(SprechtagForm form) {
    return require(form.getDate(), "Ein Sprechtag ohne Datum findet nicht statt");
  }

  static Zeitfenster zeitfenster(SprechtagForm form) {
    return new Zeitfenster(
        require(form.getStart(), "Ein Sprechtag ohne Beginn findet nicht statt"),
        require(form.getEnd(), "Ein Sprechtag ohne Ende findet nicht statt"));
  }

  static Slotdauer slotdauer(SprechtagForm form) {
    return Slotdauer.ofMinutes(
        require(form.getSlotInMinutes(), "Ohne Slot-Dauer lassen sich keine Termine bilden"));
  }

  static Schulkontakt schulkontakt(SprechtagForm form) {
    String text = form.getSchulkontakt();
    if (text == null || text.isBlank()) {
      throw new IllegalArgumentException("Ein Sprechtag ohne Schulkontakt ist unvollständig");
    }
    return Schulkontakt.of(text);
  }

  static List<KlasseId> klassen(SprechtagForm form) {
    return form.getKlasseIds().stream().map(KlasseId::of).toList();
  }

  static ErinnerungLeadTime erinnerungLeadTime(SprechtagForm form) {
    ErinnerungLeadTime leadTime = form.getErinnerungLeadTime();
    return leadTime == null ? ErinnerungLeadTime.KEINE : leadTime;
  }

  static Anmeldefrist anmeldefrist(SprechtagForm form) {
    return Anmeldefrist.ofDays(
        require(
            form.getAnmeldefristDays(), "Ein Sprechtag ohne Anmeldefrist ist unvollständig"));
  }

  /** Der Rückweg: ein gespeicherter Sprechtag als Formular. */
  static SprechtagForm toForm(Sprechtag sprechtag) {
    SprechtagForm form = new SprechtagForm();
    form.setTitle(sprechtag.title());
    form.setLocation(sprechtag.location());
    form.setDescription(sprechtag.description());
    form.setSchulkontakt(sprechtag.schulkontakt().text());
    form.setDate(sprechtag.date());
    form.setStart(sprechtag.zeitfenster().start());
    form.setEnd(sprechtag.zeitfenster().end());
    form.setSlotInMinutes(sprechtag.slotdauer().minutes());
    form.setAccessToken(sprechtag.accessToken().value());
    form.setErinnerungLeadTime(sprechtag.erinnerungLeadTime());
    form.setAnmeldefristDays(sprechtag.anmeldefrist().daysBefore());
    // Dieselbe Bedingung, die das Aggregat beim Schreiben prüft — hier nur vorgezogen, damit die
    // Oberfläche gar nicht erst zur Eingabe einlädt.
    form.setRahmenFrozen(sprechtag.status() != SprechtagStatus.ENTWURF);
    form.setKlasseIds(
        sprechtag.klassen().stream()
            .map(KlasseId::value)
            .collect(Collectors.toCollection(LinkedHashSet::new)));
    return form;
  }

  private static <T> T require(T value, String message) {
    if (value == null) {
      throw new IllegalArgumentException(message);
    }
    return value;
  }
}
