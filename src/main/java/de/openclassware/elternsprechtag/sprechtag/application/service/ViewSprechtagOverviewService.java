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
 * Builds the Sprechtag list of the Organizer.
 *
 * <p>Like the Auswertung it comes from <b>two</b> ports and is put together here in Java: the
 * Sprechtage from the query port of this context, the names of the Klassen from the
 * Schulorganisation. No SQL statement joins across the context boundary (ADR 0003) — a school has
 * dozens of Klassen, the costs are negligible.
 *
 * <p>A Klasse that no longer exists simply does not appear in the register of names and drops out
 * of the list: the Sprechtag shows what is still there today.
 *
 * <p>The {@link Datenfrist} calculates with the same {@link Aufbewahrungsfrist} as the
 * Anonymisierung run and by the same rule as its search for candidates: no Entwurf, and Buchungen
 * are not counted. That way the list never claims anything other than what the run does.
 */
@RequiredArgsConstructor
@Service
class ViewSprechtagOverviewService implements ViewSprechtagOverview {

  private final SprechtagQueries sprechtagQueries;
  private final BuchungQueries buchungQueries;
  private final Klassen klassen;
  private final Aufbewahrungsfrist aufbewahrungsfrist;

  @Override
  @Transactional(readOnly = true)
  public List<SprechtagRow> all() {
    Map<UUID, String> names = new LinkedHashMap<>();
    for (KlasseData klasse : klassen.all()) {
      names.put(klasse.id(), klasse.name());
    }

    Map<UUID, Integer> notReached = buchungQueries.notReachedBySprechtag();

    List<SprechtagRow> rows = new ArrayList<>();
    for (SprechtagQueries.SprechtagRow raw : sprechtagQueries.all()) {
      rows.add(
          new SprechtagRow(
              raw.id(),
              raw.title(),
              raw.date(),
              raw.start(),
              raw.end(),
              raw.location(),
              raw.status(),
              raw.accessToken(),
              // The port already returns the Klassen alphabetically; the selection from it keeps
              // the order.
              names.entrySet().stream()
                  .filter(entry -> raw.klasseIds().contains(entry.getKey()))
                  .map(Map.Entry::getValue)
                  .toList(),
              datenfrist(raw),
              notReached.getOrDefault(raw.id(), 0)));
    }
    return rows;
  }

  /**
   * Veröffentlichte do not have a running Aufbewahrungsfrist yet — the daily job sets them
   * abgeschlossen before it begins. The switch only happens with the remark of the run; an aborted
   * run has not set any and therefore keeps warning.
   */
  private Datenfrist datenfrist(SprechtagQueries.SprechtagRow raw) {
    return switch (raw.status()) {
      case ENTWURF, VEROEFFENTLICHT -> null;
      case ABGESCHLOSSEN, ABGESAGT ->
          raw.anonymisiertAm() != null
              ? new Datenfrist(Datenfrist.Type.REMOVED_ON, raw.anonymisiertAm().toLocalDate())
              : new Datenfrist(
                  Datenfrist.Type.AVAILABLE_UNTIL,
                  aufbewahrungsfrist.availableUntil(raw.date().atTime(raw.end())));
    };
  }
}
