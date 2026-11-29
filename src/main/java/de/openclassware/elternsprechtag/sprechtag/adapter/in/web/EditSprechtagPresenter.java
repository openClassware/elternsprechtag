package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.sprechtag.adapter.Elternlink;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.SprechtagMeldungen.Meldung;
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

  private final SelectKlassen klassenauswahl;
  private final CreateSprechtag anlegen;
  private final EditSprechtag bearbeiten;
  private final Elternlink elternlink;

  /**
   * Was die Klassen-Auswahl anbieten darf: die aktiven Klassen plus die, die dieser Sprechtag schon
   * gewählt hat. Beim Anlegen ist {@code bereitsGewaehlt} leer.
   */
  List<KlasseOption> waehlbareKlassen(Collection<UUID> bereitsGewaehlt) {
    return klassenauswahl.selectableKlassen(bereitsGewaehlt);
  }

  /** Der Elternlink zum Weitergeben — derselbe, den die Ausfall-Mail verschickt (Issue #109). */
  String elternlink(String accessToken) {
    return elternlink.zu(accessToken);
  }

  Optional<SprechtagForm> loadForm(UUID id) {
    return bearbeiten.loadForm(id);
  }

  /**
   * Legt an ({@code id == null}) oder schreibt zurück. Der Status bleibt unberührt — Speichern ist
   * kein Statuswechsel; dass es früher einer war, war der Weg, auf dem sich ein abgesagter
   * Sprechtag wiederbeleben ließ.
   */
  UUID speichere(UUID id, SprechtagForm formular) {
    if (id == null) {
      return anlegen.create(formular);
    }
    bearbeiten.edit(id, formular);
    return id;
  }

  /**
   * Legt einen neuen Sprechtag an und veröffentlicht ihn in einem Zug — der Anlege-Knopf.
   *
   * @return die Hinweise, die der View danach zeigt; leer, wenn es nichts zu sagen gibt
   */
  List<Meldung> legeAnUndVeroeffentliche(SprechtagForm formular) {
    return SprechtagMeldungen.hinweiseZu(anlegen.createAndVeroeffentlichen(formular));
  }

  /** Ein Hilfetext als i18n-Schlüssel samt Parametern — übersetzt wird am View. */
  record Hilfetext(String schluessel, Object... parameter) {}

  /**
   * Der Hilfetext unter der Anmeldefrist: der errechnete Anmeldeschluss, sobald ein Datum gewählt
   * ist; ohne Datum eine Erklärung der Frist; bei einer Frist außerhalb ihres Bereichs nichts — dort
   * spricht die Validierung. Gerechnet wird mit derselben {@link Anmeldefrist}, die das Aggregat
   * hält: Hilfetext und Elternlink sollen nie verschiedene Zeitpunkte nennen.
   *
   * <p>Bei Frist 0 schließt die Anmeldung mit dem Beginn (Issue #118), der Text nennt dann die
   * Uhrzeit — solange noch kein Beginn gewählt ist, steht dort die Erklärung.
   */
  Optional<Hilfetext> anmeldefristHilfetext(
      LocalDate datum, LocalTime beginn, Integer anmeldefristTage) {
    if (datum == null) {
      return Optional.of(new Hilfetext("edit-sprechtag.field.anmeldefrist.helper-ohne-datum"));
    }
    if (anmeldefristTage == null || !Anmeldefrist.isAllowed(anmeldefristTage)) {
      return Optional.empty();
    }
    Anmeldefrist frist = Anmeldefrist.ofDays(anmeldefristTage);
    if (!frist.closesAtStart()) {
      return Optional.of(
          new Hilfetext(
              "edit-sprechtag.field.anmeldefrist.helper",
              Formats.weekdayDateShort(frist.lastDayFor(datum))));
    }
    if (beginn == null) {
      return Optional.of(new Hilfetext("edit-sprechtag.field.anmeldefrist.helper-ohne-datum"));
    }
    LocalDateTime schluss = frist.anmeldeschlussFor(datum, beginn);
    return Optional.of(
        new Hilfetext(
            "edit-sprechtag.field.anmeldefrist.helper-mit-uhrzeit",
            Formats.weekdayDateShort(schluss.toLocalDate()),
            Formats.time(schluss.toLocalTime())));
  }

  /**
   * Der Hilfetext unter der Erinnerung — nach demselben Muster wie bei der Anmeldefrist: der Tag
   * des Versands, sobald ein Datum gewählt ist; bei 0 der Hinweis, dass keine Erinnerung läuft;
   * außerhalb der festen Optionen nichts, dort spricht die Validierung.
   */
  Optional<Hilfetext> erinnerungHilfetext(LocalDate datum, Integer erinnerungTage) {
    if (erinnerungTage == null || !ErinnerungLeadTime.isAllowed(erinnerungTage)) {
      return Optional.empty();
    }
    if (ErinnerungLeadTime.ofDays(erinnerungTage) == ErinnerungLeadTime.KEINE) {
      return Optional.of(new Hilfetext("edit-sprechtag.field.erinnerung.helper-keine"));
    }
    if (datum == null) {
      return Optional.of(new Hilfetext("edit-sprechtag.field.erinnerung.helper-ohne-datum"));
    }
    return Optional.of(
        new Hilfetext(
            "edit-sprechtag.field.erinnerung.helper",
            Formats.weekdayDateShort(datum.minusDays(erinnerungTage))));
  }
}
