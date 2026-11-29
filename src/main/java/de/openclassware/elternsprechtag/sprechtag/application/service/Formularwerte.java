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
final class Formularwerte {

  private Formularwerte() {}

  static LocalDate datum(SprechtagForm formular) {
    return verlange(formular.getDate(), "Ein Sprechtag ohne Datum findet nicht statt");
  }

  static Zeitfenster zeitfenster(SprechtagForm formular) {
    return new Zeitfenster(
        verlange(formular.getStart(), "Ein Sprechtag ohne Beginn findet nicht statt"),
        verlange(formular.getEnd(), "Ein Sprechtag ohne Ende findet nicht statt"));
  }

  static Slotdauer slotdauer(SprechtagForm formular) {
    return Slotdauer.ofMinutes(
        verlange(formular.getSlotInMinutes(), "Ohne Slot-Dauer lassen sich keine Termine bilden"));
  }

  static Schulkontakt schulkontakt(SprechtagForm formular) {
    String text = formular.getSchulkontakt();
    if (text == null || text.isBlank()) {
      throw new IllegalArgumentException("Ein Sprechtag ohne Schulkontakt ist unvollständig");
    }
    return Schulkontakt.of(text);
  }

  static List<KlasseId> klassen(SprechtagForm formular) {
    return formular.getKlasseIds().stream().map(KlasseId::of).toList();
  }

  static ErinnerungLeadTime erinnerungsVorlauf(SprechtagForm formular) {
    ErinnerungLeadTime vorlauf = formular.getErinnerungLeadTime();
    return vorlauf == null ? ErinnerungLeadTime.KEINE : vorlauf;
  }

  static Anmeldefrist anmeldefrist(SprechtagForm formular) {
    return Anmeldefrist.ofDays(
        verlange(
            formular.getAnmeldefristDays(), "Ein Sprechtag ohne Anmeldefrist ist unvollständig"));
  }

  /** Der Rückweg: ein gespeicherter Sprechtag als Formular. */
  static SprechtagForm zuFormular(Sprechtag sprechtag) {
    SprechtagForm formular = new SprechtagForm();
    formular.setTitle(sprechtag.title());
    formular.setLocation(sprechtag.location());
    formular.setDescription(sprechtag.description());
    formular.setSchulkontakt(sprechtag.schulkontakt().text());
    formular.setDate(sprechtag.date());
    formular.setStart(sprechtag.zeitfenster().start());
    formular.setEnd(sprechtag.zeitfenster().end());
    formular.setSlotInMinutes(sprechtag.slotdauer().minutes());
    formular.setAccessToken(sprechtag.accessToken().value());
    formular.setErinnerungLeadTime(sprechtag.erinnerungLeadTime());
    formular.setAnmeldefristDays(sprechtag.anmeldefrist().daysBefore());
    // Dieselbe Bedingung, die das Aggregat beim Schreiben prüft — hier nur vorgezogen, damit die
    // Oberfläche gar nicht erst zur Eingabe einlädt.
    formular.setRahmenFrozen(sprechtag.status() != SprechtagStatus.ENTWURF);
    formular.setKlasseIds(
        sprechtag.klassen().stream()
            .map(KlasseId::value)
            .collect(Collectors.toCollection(LinkedHashSet::new)));
    return formular;
  }

  private static <T> T verlange(T wert, String meldung) {
    if (wert == null) {
      throw new IllegalArgumentException(meldung);
    }
    return wert;
  }
}
