package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.Sprechtage;
import de.openclassware.elternsprechtag.sprechtag.domain.AccessToken;
import de.openclassware.elternsprechtag.sprechtag.domain.Sprechtag;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Fulfills the {@code Sprechtage} port through Spring Data JDBC. */
@RequiredArgsConstructor
@Component
class SprechtagePersistenceAdapter implements Sprechtage {

  private final SprechtagRows rows;

  @Override
  public Optional<Sprechtag> load(SprechtagId id) {
    return rows.findById(id.value()).map(SprechtagMapper::toAggregate);
  }

  @Override
  public Optional<Sprechtag> loadByAccessToken(AccessToken token) {
    return rows.findByAccessToken(token.value()).map(SprechtagMapper::toAggregate);
  }

  @Override
  public void save(Sprechtag sprechtag) {
    // Throws OptimisticLockingFailureException if the version at the root no longer matches — two
    // Organizer windows that changed the same Sprechtag at the same time.
    rows.save(SprechtagMapper.toRow(sprechtag));
  }

  @Override
  public void delete(Sprechtag sprechtag) {
    // delete(entity) instead of deleteById: only then does Spring Data JDBC check the version as
    // well and throw OptimisticLockingFailureException if the Sprechtag has been veröffentlicht in
    // the meantime.
    rows.delete(SprechtagMapper.toRow(sprechtag));
  }
}
