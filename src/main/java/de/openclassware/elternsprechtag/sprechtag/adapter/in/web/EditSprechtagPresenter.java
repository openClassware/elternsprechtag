package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.sprechtag.adapter.ZugangsLink;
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
  private final ZugangsLink zugangsLink;

  /**
   * What the Klassen selection may offer: the active Klassen plus those this Sprechtag has already
   * selected. When creating, {@code alreadySelected} is empty.
   */
  List<KlasseOption> selectableKlassen(Collection<UUID> alreadySelected) {
    return selectKlassen.selectableKlassen(alreadySelected);
  }

  /** The Zugangs-Link for passing on — the same one the Ausfall mail sends (Issue #109). */
  String zugangsLink(String accessToken) {
    return zugangsLink.urlFor(accessToken);
  }

  Optional<SprechtagForm> loadForm(UUID id) {
    return editSprechtag.loadForm(id);
  }

  /**
   * Creates ({@code id == null}) or writes back. The status stays untouched — saving is no status
   * change; that it once was one was the way by which an abgesagter Sprechtag could be revived.
   */
  UUID save(UUID id, SprechtagForm form) {
    if (id == null) {
      return createSprechtag.create(form);
    }
    editSprechtag.edit(id, form);
    return id;
  }

  /**
   * Creates a new Sprechtag and veröffentlicht it in one go — the create button.
   *
   * @return the notices the view shows afterwards; empty if there is nothing to say
   */
  List<Message> createAndVeroeffentlichen(SprechtagForm form) {
    return SprechtagMessages.noticesFor(createSprechtag.createAndVeroeffentlichen(form));
  }

  /** A help text as i18n key with parameters — it is translated at the view. */
  record HelpText(String key, Object... parameters) {}

  /**
   * The help text below the Anmeldefrist: the calculated Anmeldeschluss as soon as a date is
   * selected; without a date an explanation of the Anmeldefrist; nothing at an Anmeldefrist outside
   * its range — there the validation speaks. The calculation uses the same {@link Anmeldefrist} the
   * aggregate holds: help text and Zugangs-Link are never to name different points in time.
   *
   * <p>At Anmeldefrist 0 the Anmeldung closes with the start (Issue #118), the text then names the
   * time — as long as no start is selected yet, the explanation is there.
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
   * The help text below the Erinnerung — on the same model as for the Anmeldefrist: the day of the
   * dispatch as soon as a date is selected; at 0 the notice that no Erinnerung runs; nothing
   * outside the fixed options, there the validation speaks.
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
