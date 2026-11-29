package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.EditSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Nachtragen.NachtragenRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SelectKlassen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SelectKlassen.KlasseOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SprechtagForm;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.LehrkraftOption;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@RequiredArgsConstructor
@Component
class NachtragenPresenter {

  private final EditSprechtag editSprechtag;
  private final SelectKlassen selectKlassen;
  private final ViewBuchungOptions viewBuchungOptions;
  private final Nachtragen nachtragenUseCase;
  private final ElternsprechtagProperties properties;

  /**
   * Kopfdaten des Sprechtags, wie sie die Nachtrag-Ansicht zeigt — dieselben Felder wie
   * {@code OpenZugangsLink.PublicSprechtag}, nur über das Bearbeiten-Formular gelesen: Die
   * Organizer-Strecke kennt keinen Zugangs-Token, sondern die Sprechtag-Id aus der Route.
   */
  record SprechtagHeader(
      String title,
      LocalDate date,
      LocalTime beginn,
      LocalTime ende,
      String location,
      String description,
      int slotInMinutes,
      List<KlasseOption> klassen) {}

  /** Leeres Optional, wenn es zu dieser Id keinen Sprechtag gibt. */
  Optional<SprechtagHeader> loadSprechtag(UUID sprechtagId) {
    return editSprechtag.loadForm(sprechtagId).map(this::toHeader);
  }

  private SprechtagHeader toHeader(SprechtagForm form) {
    List<KlasseOption> klassen =
        selectKlassen.selectableKlassen(form.getKlasseIds()).stream()
            .filter(option -> form.getKlasseIds().contains(option.id()))
            .toList();
    return new SprechtagHeader(
        form.getTitle(),
        form.getDate(),
        form.getStart(),
        form.getEnd(),
        form.getLocation(),
        form.getDescription(),
        form.getSlotInMinutes(),
        klassen);
  }

  List<LehrkraftOption> loadLehrkraftOptions(UUID sprechtagId, UUID klasseId) {
    return viewBuchungOptions.loadLehrkraftOptions(sprechtagId, klasseId);
  }

  /**
   * Schreibt den Nachtrag atomar fest und gibt die Anzahl gebuchter Termine zurück. Wirft
   * {@link de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException}, {@link
   * de.openclassware.elternsprechtag.sprechtag.domain.ZeitkonfliktException} und {@link
   * de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException}.
   */
  int nachtragen(NachtragenRequest request) {
    return nachtragenUseCase.nachtragen(request);
  }

  /**
   * Ob die Ansicht den Stellvertreteradresse-Schalter überhaupt anbietet. Ohne konfigurierte
   * Adresse gäbe es nichts einzusetzen — der Schalter bliebe eine leere Behauptung.
   */
  boolean isStellvertreteradresseAvailable() {
    String address = properties.getStellvertreteradresse();
    return address != null && !address.isBlank();
  }

  String stellvertreteradresse() {
    return properties.getStellvertreteradresse();
  }
}
