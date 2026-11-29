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
 * Schließt einen Sprechtag mit dem Zugangs-Token aus dem Elternlink auf.
 *
 * <p>Gelesen wird hier ausnahmsweise über das Aggregat und nicht über einen Query-Port: Es geht um
 * genau einen Sprechtag, und die Frage „darf hier gebucht werden" ist keine Anzeigefrage — sie
 * gehört an dieselbe Stelle wie die Regel.
 *
 * <p>Ein leeres oder unbekanntes Token ergibt schlicht kein Ergebnis. Der Weg drumherum, wenn Eltern
 * ihren Link verloren haben, ist der Anruf in der Schule (`ABDECKUNG.md` Z. 98).
 */
@RequiredArgsConstructor
@Service
class SprechtagszugangService implements OpenZugangsLink {

  private final Sprechtage sprechtage;
  private final Klassen klassen;

  @Override
  @Transactional(readOnly = true)
  public Optional<PublicSprechtag> open(String accessToken) {
    if (accessToken == null || accessToken.isBlank()) {
      return Optional.empty();
    }
    return sprechtage.loadByAccessToken(AccessToken.of(accessToken)).map(this::zuAnsicht);
  }

  private PublicSprechtag zuAnsicht(Sprechtag sprechtag) {
    Set<KlasseId> teilnehmende = Set.copyOf(sprechtag.klassen());
    // Die Namen kommen aus der Schulorganisation, alphabetisch sortiert; ausgewählt wird daraus in
    // Java statt per Join über die Kontextgrenze.
    List<KlasseOption> auswahl =
        klassen.all().stream()
            .filter(klasse -> teilnehmende.contains(KlasseId.of(klasse.id())))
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
        stand(sprechtag, LocalDateTime.now()),
        sprechtag.schulkontakt().text(),
        sprechtag.anmeldefrist().lastDayFor(sprechtag.date()),
        sprechtag.anmeldefrist().closesAtStart(),
        auswahl);
  }

  private static Zugangsstand stand(Sprechtag sprechtag, LocalDateTime jetzt) {
    if (sprechtag.status() == SprechtagStatus.ABGESAGT) {
      return Zugangsstand.ABGESAGT;
    }
    if (sprechtag.status() == SprechtagStatus.ABGESCHLOSSEN) {
      return Zugangsstand.VORBEI;
    }
    if (sprechtag.acceptsElternBuchungen(jetzt)) {
      return Zugangsstand.BUCHBAR;
    }
    if (sprechtag.isAnmeldungBeendet(jetzt)) {
      return Zugangsstand.ANMELDUNG_BEENDET;
    }
    return Zugangsstand.NICHT_VERFUEGBAR;
  }
}
