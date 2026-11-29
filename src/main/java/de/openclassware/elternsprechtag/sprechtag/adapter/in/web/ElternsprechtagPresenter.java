package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungRequest;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.OpenZugangsLink;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.OpenZugangsLink.PublicSprechtag;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.LehrkraftOption;
import de.openclassware.elternsprechtag.sprechtag.domain.ElternBuchungClosedException;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminVergebenException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@RequiredArgsConstructor
@Component
class ElternsprechtagPresenter {

  private final OpenZugangsLink openZugangsLink;
  private final ViewBuchungOptions viewBuchungOptions;
  private final Buchen buchenUseCase;
  private final ElternsprechtagProperties properties;

  /** Welcher Screen der Eltern-View aus dem Zugriff folgt. */
  enum Zugang {
    BUCHBAR,
    /** Nicht mehr buchbar, aber der Sprechtag ist bekannt: Kopf und Schulkontakt. */
    HINWEISSEITE,
    NICHT_VERFUEGBAR
  }

  /**
   * Die Texte einer Hinweisseite als Übersetzungs-Keys. Anmeldung beendet (#123), vorbei und
   * abgesagt (#131) teilen den Aufbau und unterscheiden sich nur hier.
   */
  record Hinweisseite(String titleKey, String noticeKey, String contactKey) {}

  /**
   * Ergebnis der Zugriffsprüfung; {@code sprechtag} ist bei {@link Zugang#BUCHBAR} und {@link
   * Zugang#HINWEISSEITE} gesetzt, {@code hinweisseite} nur bei {@link Zugang#HINWEISSEITE}.
   */
  record ZugangResult(
      Zugang zugang, PublicSprechtag sprechtag, Hinweisseite hinweisseite) {}

  /**
   * Spiegelt den Zugangsstand des Use Case; ein unbekanntes Token ist nicht verfügbar. Keine der
   * Hinweisseiten gibt Buchungsauskunft — das Token hängt am Sprechtag, nicht an der Familie.
   */
  ZugangResult checkZugang(String accessToken) {
    Optional<PublicSprechtag> found = openZugangsLink.open(accessToken);
    if (found.isEmpty()) {
      return new ZugangResult(Zugang.NICHT_VERFUEGBAR, null, null);
    }
    PublicSprechtag sprechtag = found.get();
    return switch (sprechtag.zugangsstand()) {
      case BUCHBAR -> new ZugangResult(Zugang.BUCHBAR, sprechtag, null);
      case ANMELDUNG_BEENDET -> hinweisseite(sprechtag, "elternsprechtag.anmeldung-beendet");
      case VORBEI -> hinweisseite(sprechtag, "elternsprechtag.vorbei");
      case ABGESAGT -> hinweisseite(sprechtag, "elternsprechtag.abgesagt");
      case NICHT_VERFUEGBAR -> new ZugangResult(Zugang.NICHT_VERFUEGBAR, null, null);
    };
  }

  private static ZugangResult hinweisseite(PublicSprechtag sprechtag, String prefix) {
    return new ZugangResult(
        Zugang.HINWEISSEITE,
        sprechtag,
        new Hinweisseite(prefix + ".title", prefix + ".notice", prefix + ".contact"));
  }

  /** Ein Text als i18n-Schlüssel samt Parametern — übersetzt wird am View. */
  record Text(String key, Object... parameters) {}

  /**
   * Der Anmeldeschluss im Kopf der Buchungsseite (Issue #177). Ab einem Tag Frist zählt der letzte
   * Buchungstag ganz — „bis einschließlich" nimmt Eltern die Frage, ob er noch gilt. Bei Frist 0
   * schließt die Anmeldung mit dem Beginn (#118), der Text nennt dann die Uhrzeit, damit niemand
   * „bis zum Sprechtag" als „den ganzen Tag" liest.
   */
  Text anmeldeschluss(PublicSprechtag sprechtag) {
    String day = Formats.dateLong(sprechtag.lastBuchungDay());
    if (sprechtag.anmeldungUntilStart()) {
      return new Text(
          "elternsprechtag.anmeldeschluss.until-start", day, Formats.time(sprechtag.start()));
    }
    return new Text("elternsprechtag.anmeldeschluss.until-inclusive", day);
  }

  List<LehrkraftOption> loadLehrkraftOptions(UUID sprechtagId, UUID klasseId) {
    return viewBuchungOptions.loadLehrkraftOptions(sprechtagId, klasseId);
  }

  /**
   * Schreibt den Eltern-Submit atomar fest und gibt die Anzahl gebuchter Termine zurück. Wirft
   * {@link TerminVergebenException} und {@link ElternBuchungClosedException}.
   */
  int buchen(BuchungRequest request) {
    return buchenUseCase.buchen(request);
  }

  String getSchoolname() {
    return properties.getSchoolname();
  }
}
