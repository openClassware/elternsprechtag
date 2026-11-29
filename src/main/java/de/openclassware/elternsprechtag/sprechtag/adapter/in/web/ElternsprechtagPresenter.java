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

  /** Which screen of the Eltern view follows from the access. */
  enum Zugang {
    BUCHBAR,
    /** No longer buchbar, but the Sprechtag is known: head and Schulkontakt. */
    HINWEISSEITE,
    NICHT_VERFUEGBAR
  }

  /**
   * The texts of a Hinweisseite as translation keys. Anmeldung beendet (#123), vorbei and abgesagt
   * (#131) share the structure and differ only here.
   */
  record Hinweisseite(String titleKey, String noticeKey, String contactKey) {}

  /**
   * Result of the access check; {@code sprechtag} is set at {@link Zugang#BUCHBAR} and {@link
   * Zugang#HINWEISSEITE}, {@code hinweisseite} only at {@link Zugang#HINWEISSEITE}.
   */
  record ZugangResult(
      Zugang zugang, PublicSprechtag sprechtag, Hinweisseite hinweisseite) {}

  /**
   * Mirrors the Zugangsstand of the use case; an unknown token is nicht verfügbar. None of the
   * Hinweisseiten gives information on Buchungen — the token hangs on the Sprechtag, not on the
   * Familie.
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

  /** A text as i18n key with parameters — it is translated at the view. */
  record Text(String key, Object... parameters) {}

  /**
   * The Anmeldeschluss in the head of the Buchung page (Issue #177). From an Anmeldefrist of one
   * day on, the last Buchung day counts completely — "bis einschließlich" spares Eltern the
   * question whether it still counts. At Anmeldefrist 0 the Anmeldung closes with the start (#118),
   * the text then names the time, so that nobody reads "bis zum Sprechtag" as "the whole day".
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
   * Commits the Eltern submit atomically and returns the number of gebuchte Termine. Throws {@link
   * TerminVergebenException} and {@link ElternBuchungClosedException}.
   */
  int buchen(BuchungRequest request) {
    return buchenUseCase.buchen(request);
  }

  String getSchoolname() {
    return properties.getSchoolname();
  }
}
