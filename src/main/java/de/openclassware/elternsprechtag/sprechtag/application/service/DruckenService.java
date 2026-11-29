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
 * Baut die Tagespläne aller beteiligten Lehrkräfte und reicht sie an den Druck weiter.
 *
 * <p>Wie die Auswertung aus drei Quellen, in Java zusammengefügt — kein SQL joint über die
 * Kontextgrenze (ADR 0003): die Kopfdaten, die beteiligten Lehrkräfte aus der Schulorganisation
 * und die Slots samt geltender Buchung aus dem Query-Port dieses Kontexts.
 *
 * <p>Beteiligt ist, wer einen Lehrauftrag in einer teilnehmenden Klasse hat — dieselbe Regel wie
 * in der Auswertung, deshalb bekommt auch eine Lehrkraft ohne Buchung ihr Blatt. Dazu kommt, wer
 * keinen Lehrauftrag mehr hat, aber eine geltende Buchung: Name und Kürzel stammen dann aus der
 * Buchung, das Blatt steht am Ende. Eine Lehrkraft ohne Lehrauftrag und ohne geltende Buchung hat
 * keinen Namen, den das Blatt tragen könnte, und fehlt.
 */
@RequiredArgsConstructor
@Service
class DruckenService implements PrintTagesplan {

  private final SprechtagQueries sprechtagAnsichten;
  private final Lehrauftraege lehrauftraege;
  private final TerminQueries terminAnsichten;
  private final TagesplanPrinter tagesplandruck;

  @Override
  @Transactional(readOnly = true)
  public Optional<PrintedFile> printTagesplaene(UUID sprechtagId) {
    SprechtagId id = SprechtagId.of(sprechtagId);
    Optional<SprechtagQueries.Header> gefunden = sprechtagAnsichten.header(id);
    if (gefunden.isEmpty()) {
      return Optional.empty();
    }
    SprechtagQueries.Header sprechtag = gefunden.get();
    LocalDate anonymisiertAm =
        sprechtag.anonymisiertAm() == null ? null : sprechtag.anonymisiertAm().toLocalDate();

    // Die Query liefert chronologisch; die Gruppierung erhält die Reihenfolge je Lehrkraft.
    Map<UUID, List<TagesplanRow>> slotsJeLehrkraft = new LinkedHashMap<>();
    for (TagesplanRow slot : terminAnsichten.tagesplan(id)) {
      slotsJeLehrkraft.computeIfAbsent(slot.lehrkraftId(), k -> new ArrayList<>()).add(slot);
    }

    List<Sheet> blaetter = new ArrayList<>();
    for (LehrauftragData lehrkraft :
        Lehrkraftauswahl.jeLehrkraft(lehrauftraege, sprechtag.klasseIds())) {
      List<TagesplanRow> slots = slotsJeLehrkraft.remove(lehrkraft.lehrkraft().value());
      blaetter.add(
          new Sheet(
              lehrkraft.kuerzel(),
              lehrkraft.displayName(),
              zeilen(slots == null ? List.of() : slots, anonymisiertAm)));
    }
    for (List<TagesplanRow> slots : slotsJeLehrkraft.values()) {
      slots.stream()
          .filter(TagesplanRow::vergeben)
          .findFirst()
          .ifPresent(
              eingefroren ->
                  blaetter.add(
                      new Sheet(
                          eingefroren.lehrkraftKuerzel(),
                          eingefroren.lehrkraftName(),
                          zeilen(slots, anonymisiertAm))));
    }

    Header kopf =
        new Header(sprechtag.title(), sprechtag.date(), sprechtag.location(), anonymisiertAm);
    return Optional.of(tagesplandruck.printBundle(kopf, blaetter, jetzt()));
  }

  /**
   * Der Vermerk „Angaben entfernt am …" steht nur an der Zeile, solange der Sprechtag nicht ohnehin
   * anonymisiert ist — dann erklärt der Kopf alles. Dieselbe Regel wie in der Auswertung.
   */
  private static List<Row> zeilen(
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

  /** Minutengenau — Sekunden auf einem Papierblatt sagen niemandem etwas. */
  private static LocalDateTime jetzt() {
    return LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
  }
}
