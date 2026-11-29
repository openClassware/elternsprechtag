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
   * Header data of the Sprechtag as the Nachtragen view shows them — the same fields as {@code
   * OpenZugangsLink.PublicSprechtag}, only read through the edit form: the Organizer route knows no
   * AccessToken but the Sprechtag id from the route.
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

  /** Empty Optional if there is no Sprechtag for this id. */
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
   * Commits the Nachtragen atomically and returns the number of gebuchte Termine. Throws {@link
   * de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException}, {@link
   * de.openclassware.elternsprechtag.sprechtag.domain.ZeitkonfliktException} and {@link
   * de.openclassware.elternsprechtag.sprechtag.domain.SprechtagNotVeroeffentlichtException}.
   */
  int nachtragen(NachtragenRequest request) {
    return nachtragenUseCase.nachtragen(request);
  }

  /**
   * Whether the view offers the Stellvertreteradresse toggle at all. Without a configured address
   * there would be nothing to insert — the toggle would stay an empty claim.
   */
  boolean isStellvertreteradresseAvailable() {
    String address = properties.getStellvertreteradresse();
    return address != null && !address.isBlank();
  }

  String stellvertreteradresse() {
    return properties.getStellvertreteradresse();
  }
}
