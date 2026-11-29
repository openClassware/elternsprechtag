package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.OpenZugangsLink;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.OpenZugangsLink.Zugangsstand;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.SelectKlassen.KlasseOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Klassen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Klassen.KlasseData;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.domain.AccessToken;
import de.openclassware.elternsprechtag.sprechtag.domain.KlasseId;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opens up a Sprechtag with the Access-Token from the Zugangs-Link.
 *
 * <p>Exceptionally, reading here goes through the aggregate and not through a query port: it is
 * about exactly one Sprechtag, and the question "may anything be gebucht here" is no display
 * question — it belongs in the same place as the rule.
 *
 * <p>An empty or unknown token simply yields no result. The way around it if Eltern have lost their
 * link is the call to the school (`ABDECKUNG.md` line 98).
 */
@RequiredArgsConstructor
@Service
class OpenZugangsLinkService implements OpenZugangsLink {

  private final Sprechtage sprechtage;
  private final Klassen klassen;

  @Override
  @Transactional(readOnly = true)
  public Optional<PublicSprechtag> open(String accessToken) {
    if (accessToken == null || accessToken.isBlank()) {
      return Optional.empty();
    }
    return sprechtage.loadByAccessToken(AccessToken.of(accessToken)).map(this::toPublicSprechtag);
  }

  private PublicSprechtag toPublicSprechtag(Sprechtag sprechtag) {
    Set<KlasseId> participating = Set.copyOf(sprechtag.klassen());
    // The names come from the Schulorganisation, sorted alphabetically; the selection from them
    // happens in Java instead of by a join across the context boundary.
    List<KlasseOption> selection =
        klassen.all().stream()
            .filter(klasse -> participating.contains(KlasseId.of(klasse.id())))
            .map(klasse -> new KlasseOption(klasse.id(), klasse.name()))
            .collect(Collectors.toList());

    return new PublicSprechtag(
        sprechtag.id().value(),
        sprechtag.title(),
        sprechtag.date(),
        sprechtag.zeitfenster().start(),
        sprechtag.zeitfenster().end(),
        sprechtag.location(),
        sprechtag.description(),
        sprechtag.slotdauer().minutes(),
        zugangsstand(sprechtag, LocalDateTime.now()),
        sprechtag.schulkontakt().text(),
        sprechtag.anmeldefrist().lastDayFor(sprechtag.date()),
        sprechtag.anmeldefrist().closesAtStart(),
        selection);
  }

  private static Zugangsstand zugangsstand(Sprechtag sprechtag, LocalDateTime now) {
    if (sprechtag.status() == SprechtagStatus.ABGESAGT) {
      return Zugangsstand.ABGESAGT;
    }
    if (sprechtag.status() == SprechtagStatus.ABGESCHLOSSEN) {
      return Zugangsstand.VORBEI;
    }
    if (sprechtag.acceptsElternBuchungen(now)) {
      return Zugangsstand.BUCHBAR;
    }
    if (sprechtag.isAnmeldungBeendet(now)) {
      return Zugangsstand.ANMELDUNG_BEENDET;
    }
    return Zugangsstand.NICHT_VERFUEGBAR;
  }
}
