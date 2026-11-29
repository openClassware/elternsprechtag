package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Termine;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.Termin;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Erfüllt den {@code Termine}-Port über Spring Data JDBC. */
@RequiredArgsConstructor
@Component
class TerminePersistenceAdapter implements Termine {

  private final TerminRows rows;

  @Override
  public Optional<Termin> load(TerminId id) {
    return rows.findById(id.value()).map(TerminMapper::toAggregate);
  }

  @Override
  public Optional<Termin> loadByBuchung(BuchungId buchung) {
    return rows
        .findTerminIdByBuchung(buchung.value())
        .flatMap(rows::findById)
        .map(TerminMapper::toAggregate);
  }

  @Override
  public void save(Termin termin) {
    // Wirft OptimisticLockingFailureException, wenn die Version am Root nicht mehr passt — der
    // Konfliktfall, den der Buchungs-Use-Case in TerminBelegtException übersetzt.
    rows.save(TerminMapper.toRow(termin));
  }

  @Override
  public void saveAll(List<Termin> termine) {
    List<TerminRow> all = new ArrayList<>(termine.size());
    for (Termin termin : termine) {
      all.add(TerminMapper.toRow(termin));
    }
    rows.saveAll(all);
  }

  @Override
  public boolean existFor(SprechtagId sprechtag) {
    return rows.countForSprechtag(sprechtag.value()) > 0;
  }

  @Override
  public boolean wasGebucht(SprechtagId sprechtag) {
    return rows.countBuchungenForSprechtag(sprechtag.value()) > 0;
  }

  @Override
  public void deleteFor(SprechtagId sprechtag) {
    rows.deleteForSprechtag(sprechtag.value());
  }
}
