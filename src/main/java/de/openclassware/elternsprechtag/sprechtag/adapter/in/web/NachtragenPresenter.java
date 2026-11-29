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

  private final EditSprechtag bearbeiten;
  private final SelectKlassen klassenauswahl;
  private final ViewBuchungOptions buchungsoptionen;
  private final Nachtragen nachtragenUseCase;
  private final ElternsprechtagProperties properties;

  /**
   * Kopfdaten des Sprechtags, wie sie die Nachtrag-Ansicht zeigt — dieselben Felder wie
   * {@code OpenZugangsLink.PublicSprechtag}, nur über das Bearbeiten-Formular gelesen: Die
   * Organizer-Strecke kennt keinen Zugangs-Token, sondern die Sprechtag-Id aus der Route.
   */
  record SprechtagKopf(
      String titel,
      LocalDate datum,
      LocalTime beginn,
      LocalTime ende,
      String ort,
      String beschreibung,
      int slotInMinuten,
      List<KlasseOption> klassen) {}

  /** Leeres Optional, wenn es zu dieser Id keinen Sprechtag gibt. */
  Optional<SprechtagKopf> ladeSprechtag(UUID sprechtagId) {
    return bearbeiten.loadForm(sprechtagId).map(this::zuKopf);
  }

  private SprechtagKopf zuKopf(SprechtagForm formular) {
    List<KlasseOption> klassen =
        klassenauswahl.selectableKlassen(formular.getKlasseIds()).stream()
            .filter(option -> formular.getKlasseIds().contains(option.id()))
            .toList();
    return new SprechtagKopf(
        formular.getTitle(),
        formular.getDate(),
        formular.getStart(),
        formular.getEnd(),
        formular.getLocation(),
        formular.getDescription(),
        formular.getSlotInMinutes(),
        klassen);
  }

  List<LehrkraftOption> ladeLehrkraftOptionen(UUID sprechtagId, UUID klasseId) {
    return buchungsoptionen.loadLehrkraftOptions(sprechtagId, klasseId);
  }

  /**
   * Schreibt den Nachtrag atomar fest und gibt die Anzahl gebuchter Termine zurück. Wirft
   * {@link de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException}, {@link
   * de.openclassware.elternsprechtag.sprechtag.domain.ZeitkonfliktException} und {@link
   * de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException}.
   */
  int trageNach(NachtragenRequest anfrage) {
    return nachtragenUseCase.nachtragen(anfrage);
  }

  /**
   * Ob die Ansicht den Stellvertreteradresse-Schalter überhaupt anbietet. Ohne konfigurierte
   * Adresse gäbe es nichts einzusetzen — der Schalter bliebe eine leere Behauptung.
   */
  boolean stellvertreteradresseVerfuegbar() {
    String adresse = properties.getStellvertreteradresse();
    return adresse != null && !adresse.isBlank();
  }

  String stellvertreteradresse() {
    return properties.getStellvertreteradresse();
  }
}
