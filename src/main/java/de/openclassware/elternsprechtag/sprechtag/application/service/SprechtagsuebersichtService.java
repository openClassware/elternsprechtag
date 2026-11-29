package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewSprechtagOverview;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Klassen;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Klassen.KlasseData;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.domain.Aufbewahrungsfrist;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Baut die Sprechtag-Liste des Organizers.
 *
 * <p>Wie die Auswertung entsteht sie aus <b>zwei</b> Ports und wird hier in Java zusammengefügt: die
 * Sprechtage aus dem Query-Port dieses Kontexts, die Klassennamen aus der Schulorganisation. Kein
 * SQL-Statement joint über die Kontextgrenze (ADR 0003) — eine Schule hat Dutzende Klassen, die
 * Kosten sind vernachlässigbar.
 *
 * <p>Eine Klasse, die es nicht mehr gibt, erscheint schlicht nicht im Namen-Register und fällt aus
 * der Liste: Der Sprechtag zeigt, was heute noch da ist.
 *
 * <p>Die {@link Datenfrist} rechnet mit derselben {@link Aufbewahrungsfrist} wie der
 * Anonymisierungs-Lauf und nach derselben Regel wie seine Kandidatensuche: kein Entwurf, und
 * Buchungen werden nicht gezählt. So behauptet die Liste nie etwas anderes, als der Lauf tut.
 */
@RequiredArgsConstructor
@Service
class SprechtagsuebersichtService implements ViewSprechtagOverview {

  private final SprechtagQueries ansichten;
  private final BuchungQueries buchungsAnsichten;
  private final Klassen klassen;
  private final Aufbewahrungsfrist frist;

  @Override
  @Transactional(readOnly = true)
  public List<SprechtagRow> all() {
    Map<UUID, String> namen = new LinkedHashMap<>();
    for (KlasseData klasse : klassen.all()) {
      namen.put(klasse.id(), klasse.name());
    }

    Map<UUID, Integer> nichtErreicht = buchungsAnsichten.notReachedBySprechtag();

    List<SprechtagRow> zeilen = new ArrayList<>();
    for (SprechtagQueries.SprechtagRow roh : ansichten.all()) {
      zeilen.add(
          new SprechtagRow(
              roh.id(),
              roh.title(),
              roh.date(),
              roh.start(),
              roh.end(),
              roh.location(),
              roh.status(),
              roh.accessToken(),
              // Der Port liefert die Klassen bereits alphabetisch; die Auswahl daraus erhält die
              // Reihenfolge.
              namen.entrySet().stream()
                  .filter(eintrag -> roh.klasseIds().contains(eintrag.getKey()))
                  .map(Map.Entry::getValue)
                  .toList(),
              datenfrist(roh),
              nichtErreicht.getOrDefault(roh.id(), 0)));
    }
    return zeilen;
  }

  /**
   * Veröffentlichte haben noch keine laufende Frist — der Tagesjob schließt sie ab, bevor sie
   * beginnt. Umgesprungen wird erst mit dem Vermerk des Laufs; ein abgebrochener Lauf hat keinen
   * gesetzt und warnt deshalb weiter.
   */
  private Datenfrist datenfrist(SprechtagQueries.SprechtagRow roh) {
    return switch (roh.status()) {
      case ENTWURF, VEROEFFENTLICHT -> null;
      case ABGESCHLOSSEN, ABGESAGT ->
          roh.anonymisiertAm() != null
              ? new Datenfrist(Datenfrist.Type.REMOVED_ON, roh.anonymisiertAm().toLocalDate())
              : new Datenfrist(
                  Datenfrist.Type.AVAILABLE_UNTIL,
                  frist.availableUntil(roh.date().atTime(roh.end())));
    };
  }
}
