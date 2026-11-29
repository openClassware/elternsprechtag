package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.sprechtag.adapter.Elternlink;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.SprechtagMessages.Message;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.CreateSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.EditSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SelectKlassen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SelectKlassen.KlasseOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SprechtagForm;
import de.openclassware.elternsprechtag.sprechtag.domain.Anmeldefrist;
import de.openclassware.elternsprechtag.sprechtag.domain.ErinnerungLeadTime;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@RequiredArgsConstructor
@Component
class EditSprechtagPresenter {

  private final SelectKlassen selectKlassen;
  private final CreateSprechtag createSprechtag;
  private final EditSprechtag editSprechtag;
  private final Elternlink zugangsLink;

  /**
   * Was die Klassen-Auswahl anbieten darf: die aktiven Klassen plus die, die dieser Sprechtag schon
   * gewählt hat. Beim Anlegen ist {@code alreadySelected} leer.
   */
  List<KlasseOption> selectableKlassen(Collection<UUID> alreadySelected) {
    return selectKlassen.selectableKlassen(alreadySelected);
  }

  /** Der Elternlink zum Weitergeben — derselbe, den die Ausfall-Mail verschickt (Issue #109). */
  String zugangsLink(String accessToken) {
    return zugangsLink.zu(accessToken);
  }

  Optional<SprechtagForm> loadForm(UUID id) {
    return editSprechtag.loadForm(id);
  }

  /**
   * Legt an ({@code id == null}) oder schreibt zurück. Der Status bleibt unberührt — Speichern ist
   * kein Statuswechsel; dass es früher einer war, war der Weg, auf dem sich ein abgesagter
   * Sprechtag wiederbeleben ließ.
   */
  UUID save(UUID id, SprechtagForm form) {
    if (id == null) {
      return createSprechtag.create(form);
    }
    editSprechtag.edit(id, form);
    return id;
  }

  /**
   * Legt einen neuen Sprechtag an und veröffentlicht ihn in einem Zug — der Anlege-Knopf.
   *
   * @return die Hinweise, die der View danach zeigt; leer, wenn es nichts zu sagen gibt
   */
  List<Message> createAndVeroeffentlichen(SprechtagForm form) {
    return SprechtagMessages.noticesFor(createSprechtag.createAndVeroeffentlichen(form));
  }

  /** Ein Hilfetext als i18n-Schlüssel samt Parametern — übersetzt wird am View. */
  record HelpText(String key, Object... parameters) {}

  /**
   * Der Hilfetext unter der Anmeldefrist: der errechnete Anmeldeschluss, sobald ein Datum gewählt
   * ist; ohne Datum eine Erklärung der Frist; bei einer Frist außerhalb ihres Bereichs nichts — dort
   * spricht die Validierung. Gerechnet wird mit derselben {@link Anmeldefrist}, die das Aggregat
   * hält: Hilfetext und Elternlink sollen nie verschiedene Zeitpunkte nennen.
   *
   * <p>Bei Frist 0 schließt die Anmeldung mit dem Beginn (Issue #118), der Text nennt dann die
   * Uhrzeit — solange noch kein Beginn gewählt ist, steht dort die Erklärung.
   */
  Optional<HelpText> anmeldefristHelpText(
      LocalDate date, LocalTime start, Integer anmeldefristDays) {
    if (date == null) {
      return Optional.of(new HelpText("edit-sprechtag.field.anmeldefrist.helper-without-date"));
    }
    if (anmeldefristDays == null || !Anmeldefrist.isAllowed(anmeldefristDays)) {
      return Optional.empty();
    }
    Anmeldefrist anmeldefrist = Anmeldefrist.ofDays(anmeldefristDays);
    if (!anmeldefrist.closesAtStart()) {
      return Optional.of(
          new HelpText(
              "edit-sprechtag.field.anmeldefrist.helper",
              Formats.weekdayDateShort(anmeldefrist.lastDayFor(date))));
    }
    if (start == null) {
      return Optional.of(new HelpText("edit-sprechtag.field.anmeldefrist.helper-without-date"));
    }
    LocalDateTime anmeldeschluss = anmeldefrist.anmeldeschlussFor(date, start);
    return Optional.of(
        new HelpText(
            "edit-sprechtag.field.anmeldefrist.helper-with-time",
            Formats.weekdayDateShort(anmeldeschluss.toLocalDate()),
            Formats.time(anmeldeschluss.toLocalTime())));
  }

  /**
   * Der Hilfetext unter der Erinnerung — nach demselben Muster wie bei der Anmeldefrist: der Tag
   * des Versands, sobald ein Datum gewählt ist; bei 0 der Hinweis, dass keine Erinnerung läuft;
   * außerhalb der festen Optionen nichts, dort spricht die Validierung.
   */
  Optional<HelpText> erinnerungHelpText(LocalDate date, Integer erinnerungDays) {
    if (erinnerungDays == null || !ErinnerungLeadTime.isAllowed(erinnerungDays)) {
      return Optional.empty();
    }
    if (ErinnerungLeadTime.ofDays(erinnerungDays) == ErinnerungLeadTime.KEINE) {
      return Optional.of(new HelpText("edit-sprechtag.field.erinnerung.helper-none"));
    }
    if (date == null) {
      return Optional.of(new HelpText("edit-sprechtag.field.erinnerung.helper-without-date"));
    }
    return Optional.of(
        new HelpText(
            "edit-sprechtag.field.erinnerung.helper",
            Formats.weekdayDateShort(date.minusDays(erinnerungDays))));
  }
}
