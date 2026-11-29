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
 * Translates between the raw {@link SprechtagForm} of the user interface and the values of the
 * domain.
 *
 * <p>Here lies the boundary at which "some {@code Integer}" becomes a {@link Slotdauer} — and with
 * it the place where an empty input fails instead of surfacing later as a {@code
 * NullPointerException} (`ABDECKUNG.md` line 95). The messages are a fallback for the way around
 * the form validation; normally the binder catches these cases.
 */
final class FormValues {

  private FormValues() {}

  static LocalDate date(SprechtagForm form) {
    return require(form.getDate(), "A Sprechtag without a date does not take place");
  }

  static Zeitfenster zeitfenster(SprechtagForm form) {
    return new Zeitfenster(
        require(form.getStart(), "A Sprechtag without a start does not take place"),
        require(form.getEnd(), "A Sprechtag without an end does not take place"));
  }

  static Slotdauer slotdauer(SprechtagForm form) {
    return Slotdauer.ofMinutes(
        require(form.getSlotInMinutes(), "Without a Slotdauer no Termine can be formed"));
  }

  static Schulkontakt schulkontakt(SprechtagForm form) {
    String text = form.getSchulkontakt();
    if (text == null || text.isBlank()) {
      throw new IllegalArgumentException("A Sprechtag without a Schulkontakt is incomplete");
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
            form.getAnmeldefristDays(), "A Sprechtag without an Anmeldefrist is incomplete"));
  }

  /** The way back: a stored Sprechtag as a form. */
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
    // The same condition the aggregate checks when writing — only brought forward here so that the
    // user interface does not invite input in the first place.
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
