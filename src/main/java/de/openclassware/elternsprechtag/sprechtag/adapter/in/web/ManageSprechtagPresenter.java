package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.sprechtag.adapter.ZugangsLink;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Absagen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.DuplicateSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Loeschen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SupplementTermine;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview.SprechtagRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Veroeffentlichen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RevertToEntwurf;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.SprechtagMessages.Message;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@RequiredArgsConstructor
@Component
class ManageSprechtagPresenter {

  private final ViewSprechtagOverview viewSprechtagOverview;
  private final Veroeffentlichen veroeffentlichen;
  private final Absagen absagen;
  private final RevertToEntwurf revertToEntwurf;
  private final DuplicateSprechtag duplicateSprechtag;
  private final Loeschen loeschen;
  private final ZugangsLink zugangsLink;
  private final SupplementTermine supplementTermine;

  List<SprechtagRow> findAllSprechtage() {
    return viewSprechtagOverview.all();
  }

  /**
   * Names of the Lehrkräfte without Termine, shown as an offer in the menu — only a veröffentlichter
   * Sprechtag can have any.
   */
  List<String> lehrkraefteWithoutTermine(UUID id, SprechtagStatus status) {
    if (status != SprechtagStatus.VEROEFFENTLICHT) {
      return List.of();
    }
    return supplementTermine.lehrkraefteWithoutTermine(id).stream()
        .map(SupplementTermine.LehrkraftRef::name)
        .toList();
  }

  /** Creates the missing Termine; returns how many came into being. */
  int supplementTermine(UUID id) {
    return supplementTermine.supplementTermine(id);
  }

  /** The Zugangs-Link for passing on — the same one the Ausfall mail sends (Issue #109). */
  String zugangsLink(String accessToken) {
    return zugangsLink.urlFor(accessToken);
  }

  /**
   * Filters the Sprechtage by status and title search term. {@code status == null} means "all"; the
   * query is normalized (trimmed, lower case) and searched as a substring in the title.
   */
  List<SprechtagRow> filter(List<SprechtagRow> all, SprechtagStatus status, String query) {
    String needle = query == null ? "" : query.trim().toLowerCase(Locale.GERMANY);
    return all.stream()
        .filter(sprechtag -> status == null || sprechtag.status() == status)
        .filter(sprechtag -> sprechtag.title().toLowerCase(Locale.GERMANY).contains(needle))
        .toList();
  }

  /**
   * Switches the Sprechtag to the selected target status — every way has its own use case, and each
   * checks at the aggregate whether it can be taken. That the user interface offers an entry means
   * nothing: the menu comes into being from a read model and may be outdated.
   *
   * @return empty if there is nothing to say — otherwise the reason for the refusal or the notices
   *     on the Veröffentlichen: without a single Termin, Anmeldeschluss already past
   */
  List<Message> changeStatus(UUID id, SprechtagStatus target) {
    try {
      return switch (target) {
        case VEROEFFENTLICHT ->
            SprechtagMessages.noticesFor(veroeffentlichen.veroeffentlichen(id));
        case ABGESAGT -> {
          absagen.absagen(id);
          yield List.of();
        }
        case ENTWURF -> {
          revertToEntwurf.revertToEntwurf(id);
          yield List.of();
        }
        // Not done by hand: abgeschlossen happens through the daily job alone (#166).
        case ABGESCHLOSSEN -> List.of();
      };
    } catch (RuntimeException error) {
      return List.of(SprechtagMessages.messageFor(error));
    }
  }

  /**
   * Number of Schüler affected by an Absage (active Buchungen, per address and Schüler once) — for
   * the confirmation dialog before the Absagen.
   */
  long countAffectedEmpfaenger(UUID id) {
    return absagen.countAffectedEmpfaenger(id);
  }

  UUID duplicate(UUID id) {
    return duplicateSprechtag.duplicate(id);
  }

  /**
   * Löschen of the Entwurf. As with the status change: that the menu offers the entry means nothing
   * — whether the Sprechtag is still an Entwurf is checked by the aggregate at the click.
   *
   * @return empty if it was gelöscht (or there was nothing left to löschen) — otherwise the reason
   *     for the refusal
   */
  List<Message> loeschen(UUID id) {
    try {
      loeschen.loeschen(id);
      return List.of();
    } catch (RuntimeException error) {
      return List.of(SprechtagMessages.messageFor(error));
    }
  }
}
