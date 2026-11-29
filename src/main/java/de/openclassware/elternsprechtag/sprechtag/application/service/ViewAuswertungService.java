package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries.AuswertungRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege.LehrauftragData;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the Termin plan per participating Lehrkraft.
 *
 * <p>The read model comes from <b>three</b> ports and is put together here in Java: the
 * participating Lehrkräfte from the Schulorganisation, the Buchung rows and the number of
 * entfallene Termine from the query ports of this context. No SQL statement joins across the
 * context boundary — a Sprechtag has about 30 Lehrkräfte, the costs are negligible (ADR 0003).
 *
 * <p>Participating is a Lehrkraft who has a Lehrauftrag in a participating Klasse — that is why
 * those without a Buchung appear as well.
 */
@RequiredArgsConstructor
@Service
class ViewAuswertungService implements ViewAuswertung {

  private final SprechtagQueries sprechtagQueries;
  private final Lehrauftraege lehrauftraege;
  private final BuchungQueries buchungQueries;
  private final TerminQueries terminQueries;

  @Override
  @Transactional(readOnly = true)
  public Optional<SprechtagAuswertung> viewAuswertung(UUID sprechtagId) {
    SprechtagId id = SprechtagId.of(sprechtagId);
    Optional<SprechtagQueries.Header> found = sprechtagQueries.header(id);
    if (found.isEmpty()) {
      return Optional.empty();
    }
    SprechtagQueries.Header header = found.get();

    Map<UUID, Integer> entfalleneByLehrkraft = new LinkedHashMap<>();
    for (TerminQueries.EntfallenRow row : terminQueries.entfalleneByLehrkraft(id)) {
      entfalleneByLehrkraft.put(row.lehrkraftId(), row.count());
    }

    // The query already returns chronologically; the grouping keeps the order, so that every list
    // of rows stays sorted. Buchungen that hold and stornierte ones end up in separate lists — only
    // what holds is counted (Issue #129).
    Map<UUID, List<BuchungRow>> rowsByLehrkraft = new LinkedHashMap<>();
    Map<UUID, List<BuchungRow>> stornierteByLehrkraft = new LinkedHashMap<>();
    Map<UUID, AuswertungRow> firstRowByLehrkraft = new LinkedHashMap<>();
    for (AuswertungRow raw : buchungQueries.buchungenForAuswertung(id)) {
      firstRowByLehrkraft.putIfAbsent(raw.lehrkraftId(), raw);
      (raw.storniert() ? stornierteByLehrkraft : rowsByLehrkraft)
          .computeIfAbsent(raw.lehrkraftId(), k -> new ArrayList<>())
          .add(
              new BuchungRow(
                  raw.buchungId(),
                  raw.startTime(),
                  raw.schuelerName(),
                  raw.klasse(),
                  raw.fach(),
                  raw.elternName(),
                  raw.notiz(),
                  raw.storniert(),
                  raw.entfallen(),
                  raw.anonymisiertAm() == null ? null : raw.anonymisiertAm().toLocalDate()));
    }

    List<LehrkraftPlan> plans = new ArrayList<>();
    // Participating is who has a Lehrauftrag in a participating Klasse — that is why those without
    // a Buchung appear as well.
    for (LehrauftragData lehrkraft :
        LehrkraftSelection.byLehrkraft(lehrauftraege, header.klasseIds())) {
      UUID lehrkraftId = lehrkraft.lehrkraft().value();
      List<BuchungRow> rows = rowsByLehrkraft.getOrDefault(lehrkraftId, List.of());
      plans.add(
          new LehrkraftPlan(
              lehrkraftId,
              lehrkraft.kuerzel(),
              lehrkraft.displayName(),
              rows.size(),
              entfalleneByLehrkraft.getOrDefault(lehrkraftId, 0),
              rows,
              stornierteByLehrkraft.getOrDefault(lehrkraftId, List.of())));
      firstRowByLehrkraft.remove(lehrkraftId);
    }
    // What is left now belongs to Lehrkräfte without a current Lehrauftrag — an import removed it
    // after the Termine had been gebucht. Their Buchungen stay visible nevertheless: the Termin
    // plan of a Sprechtag should not depend on what the Stammdaten say today. Name and Kürzel come
    // from the Buchung itself, and these plans stand at the end — the frozen display name does not
    // yield a last name by which they could be sorted in.
    for (Map.Entry<UUID, AuswertungRow> remaining : firstRowByLehrkraft.entrySet()) {
      UUID lehrkraftId = remaining.getKey();
      AuswertungRow frozen = remaining.getValue();
      List<BuchungRow> rows = rowsByLehrkraft.getOrDefault(lehrkraftId, List.of());
      plans.add(
          new LehrkraftPlan(
              lehrkraftId,
              frozen.lehrkraftKuerzel(),
              frozen.lehrkraftName(),
              rows.size(),
              entfalleneByLehrkraft.getOrDefault(lehrkraftId, 0),
              rows,
              stornierteByLehrkraft.getOrDefault(lehrkraftId, List.of())));
    }
    LocalDate anonymisiertAm =
        header.anonymisiertAm() == null ? null : header.anonymisiertAm().toLocalDate();
    return Optional.of(
        new SprechtagAuswertung(
            header.title(), header.date(), header.status(), anonymisiertAm, plans, notReached(id)));
  }

  /** The query already returns one row per message — here it is only translated. */
  private List<NotReached> notReached(SprechtagId id) {
    return buchungQueries.notReached(id).stream()
        .map(
            row ->
                new NotReached(
                    row.type(),
                    row.timestamp(),
                    row.elternEmail(),
                    row.schuelerName(),
                    row.klasse(),
                    row.elternNames()))
        .toList();
  }
}
