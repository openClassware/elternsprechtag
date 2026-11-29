package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.sprechtag.adapter.Elternlink;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Absagen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.DuplicateSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Loeschen;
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
  private final Elternlink zugangsLink;

  List<SprechtagRow> findAllSprechtage() {
    return viewSprechtagOverview.all();
  }

  /** Der Elternlink zum Weitergeben — derselbe, den die Ausfall-Mail verschickt (Issue #109). */
  String zugangsLink(String accessToken) {
    return zugangsLink.zu(accessToken);
  }

  /**
   * Filtert die Sprechtage nach Status und Titel-Suchbegriff. {@code status == null} bedeutet „alle";
   * die Query wird normalisiert (getrimmt, kleingeschrieben) und als Teilstring im Titel gesucht.
   */
  List<SprechtagRow> filter(List<SprechtagRow> all, SprechtagStatus status, String query) {
    String needle = query == null ? "" : query.trim().toLowerCase(Locale.GERMANY);
    return all.stream()
        .filter(sprechtag -> status == null || sprechtag.status() == status)
        .filter(sprechtag -> sprechtag.title().toLowerCase(Locale.GERMANY).contains(needle))
        .toList();
  }

  /**
   * Schaltet den Sprechtag auf den gewählten Zielstatus — jeder Weg hat seinen eigenen Use Case, und
   * jeder prüft am Aggregat, ob er gangbar ist. Dass die Oberfläche einen Eintrag anbietet, heißt
   * nichts: Das Menü entsteht aus einem Read-Modell und darf veraltet sein.
   *
   * @return leer, wenn es nichts zu sagen gibt — sonst die Begründung der Weigerung oder die
   *     Hinweise zum Veröffentlichen: ohne einen einzigen Termin, Anmeldeschluss schon vorbei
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
        // Kein Handgriff: Abgeschlossen wird allein durch den Tagesjob (#166).
        case ABGESCHLOSSEN -> List.of();
      };
    } catch (RuntimeException error) {
      return List.of(SprechtagMessages.messageFor(error));
    }
  }

  /**
   * Anzahl der von einer Absage betroffenen Kinder (aktive Buchungen, je Adresse und Kind einmal) —
   * für den Bestätigungsdialog vor dem Absagen.
   */
  long countAffectedEmpfaenger(UUID id) {
    return absagen.countAffectedEmpfaenger(id);
  }

  UUID duplicate(UUID id) {
    return duplicateSprechtag.duplicate(id);
  }

  /**
   * Löscht den Entwurf. Wie beim Statuswechsel gilt: Dass das Menü den Eintrag anbietet, heißt
   * nichts — ob der Sprechtag noch ein Entwurf ist, prüft das Aggregat beim Klick.
   *
   * @return leer, wenn gelöscht wurde (oder es nichts mehr zu löschen gab) — sonst die Begründung
   *     der Weigerung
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
