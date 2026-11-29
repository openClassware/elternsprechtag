package de.openclassware.elternsprechtag.sprechtag.application.service;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.PrintTagesplan;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Lehrauftraege.LehrauftragData;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter.Header;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter.Row;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter.Sheet;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries.TagesplanRow;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the Tagespläne of all participating Lehrkräfte and passes them on to be printed.
 *
 * <p>Like the Auswertung from three sources, put together in Java — no SQL joins across the context
 * boundary (ADR 0003): the header data, the participating Lehrkräfte from the Schulorganisation and
 * the Slots together with the Buchung that holds from the query port of this context.
 *
 * <p>Participating is who has a Lehrauftrag in a participating Klasse — the same rule as in the
 * Auswertung, that is why a Lehrkraft without a Buchung gets its sheet, too. Added to that is who
 * no longer has a Lehrauftrag but a Buchung that holds: name and Kürzel then come from the Buchung,
 * the sheet stands at the end. A Lehrkraft without a Lehrauftrag and without a Buchung that holds
 * has no name the sheet could carry, and is missing.
 */
@RequiredArgsConstructor
@Service
class PrintTagesplanService implements PrintTagesplan {

  private final SprechtagQueries sprechtagQueries;
  private final Lehrauftraege lehrauftraege;
  private final TerminQueries terminQueries;
  private final TagesplanPrinter tagesplanPrinter;

  @Override
  @Transactional(readOnly = true)
  public Optional<PrintedFile> printTagesplaene(UUID sprechtagId) {
    SprechtagId id = SprechtagId.of(sprechtagId);
    Optional<SprechtagQueries.Header> found = sprechtagQueries.header(id);
    if (found.isEmpty()) {
      return Optional.empty();
    }
    SprechtagQueries.Header sprechtag = found.get();
    LocalDate anonymisiertAm =
        sprechtag.anonymisiertAm() == null ? null : sprechtag.anonymisiertAm().toLocalDate();

    // The query returns chronologically; the grouping keeps the order per Lehrkraft.
    Map<UUID, List<TagesplanRow>> slotsByLehrkraft = new LinkedHashMap<>();
    for (TagesplanRow slot : terminQueries.tagesplan(id)) {
      slotsByLehrkraft.computeIfAbsent(slot.lehrkraftId(), k -> new ArrayList<>()).add(slot);
    }

    List<Sheet> sheets = new ArrayList<>();
    for (LehrauftragData lehrkraft :
        LehrkraftSelection.byLehrkraft(lehrauftraege, sprechtag.klasseIds())) {
      List<TagesplanRow> slots = slotsByLehrkraft.remove(lehrkraft.lehrkraft().value());
      sheets.add(
          new Sheet(
              lehrkraft.kuerzel(),
              lehrkraft.displayName(),
              rows(slots == null ? List.of() : slots, anonymisiertAm)));
    }
    for (List<TagesplanRow> slots : slotsByLehrkraft.values()) {
      slots.stream()
          .filter(TagesplanRow::vergeben)
          .findFirst()
          .ifPresent(
              frozen ->
                  sheets.add(
                      new Sheet(
                          frozen.lehrkraftKuerzel(),
                          frozen.lehrkraftName(),
                          rows(slots, anonymisiertAm))));
    }

    Header header =
        new Header(sprechtag.title(), sprechtag.date(), sprechtag.location(), anonymisiertAm);
    return Optional.of(tagesplanPrinter.printBundle(header, sheets, now()));
  }

  /**
   * The remark "Angaben entfernt am …" only stands in the row as long as the Sprechtag is not
   * anonymisiert anyway — then the header explains everything. The same rule as in the Auswertung.
   */
  private static List<Row> rows(
      List<TagesplanRow> slots, LocalDate sprechtagAnonymisiertAm) {
    return slots.stream()
        .map(
            slot ->
                new Row(
                    slot.startTime(),
                    !slot.vergeben(),
                    slot.schuelerName(),
                    slot.klasse(),
                    slot.fach(),
                    slot.elternName(),
                    slot.notiz(),
                    sprechtagAnonymisiertAm != null || slot.anonymisiertAm() == null
                        ? null
                        : slot.anonymisiertAm().toLocalDate()))
        .toList();
  }

  /** To the minute — seconds on a sheet of paper mean nothing to anybody. */
  private static LocalDateTime now() {
    return LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
  }
}
