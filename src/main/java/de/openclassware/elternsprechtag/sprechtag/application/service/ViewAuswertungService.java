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
 * Baut den Terminplan je beteiligter Lehrkraft.
 *
 * <p>Das Read-Modell entsteht aus <b>drei</b> Ports und wird hier in Java zusammengefügt: die
 * beteiligten Lehrkräfte aus der Schulorganisation, die Buchungszeilen und die Anzahl entfallener
 * Termine aus den Query-Ports dieses Kontexts. Kein SQL-Statement joint über die Kontextgrenze —
 * ein Sprechtag hat rund 30 Lehrkräfte, die Kosten sind vernachlässigbar (ADR 0003).
 *
 * <p>Beteiligt ist eine Lehrkraft, die einen Lehrauftrag in einer teilnehmenden Klasse hat — deshalb
 * erscheint auch, wer keine Buchung hat.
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

    // Die Query liefert bereits chronologisch; die Gruppierung erhält die Reihenfolge, sodass jede
    // Zeilenliste sortiert bleibt. Geltende und stornierte Buchungen landen in getrennten Listen —
    // gezählt wird nur, was gilt (Issue #129).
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
    // Beteiligt ist, wer einen Lehrauftrag in einer teilnehmenden Klasse hat — deshalb erscheint
    // auch, wer keine Buchung hat.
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
    // Was jetzt noch übrig ist, gehört Lehrkräften ohne aktuellen Lehrauftrag — ein Import hat ihn
    // entfernt, nachdem gebucht wurde. Ihre Buchungen bleiben trotzdem sichtbar: Der Terminplan
    // eines Sprechtags soll nicht davon abhängen, was die Stammdaten heute sagen. Name und Kürzel
    // stammen aus der Buchung selbst, und diese Pläne stehen am Ende — einen Nachnamen, nach dem
    // sich einsortieren ließe, gibt der eingefrorene Anzeigename nicht her.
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

  /** Die Query liefert bereits je Nachricht eine Zeile — hier wird nur übersetzt. */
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
