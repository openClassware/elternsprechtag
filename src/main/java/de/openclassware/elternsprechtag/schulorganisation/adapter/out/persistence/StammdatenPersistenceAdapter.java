package de.openclassware.elternsprechtag.schulorganisation.adapter.out.persistence;

import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Faecher;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Klassen;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Lehrauftraege;
import de.openclassware.elternsprechtag.schulorganisation.application.port.out.Lehrkraefte;
import de.openclassware.elternsprechtag.schulorganisation.domain.Fach;
import de.openclassware.elternsprechtag.schulorganisation.domain.FachId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Klasse;
import de.openclassware.elternsprechtag.schulorganisation.domain.KlasseId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrauftrag;
import de.openclassware.elternsprechtag.schulorganisation.domain.LehrauftragId;
import de.openclassware.elternsprechtag.schulorganisation.domain.Lehrkraft;
import de.openclassware.elternsprechtag.schulorganisation.domain.LehrkraftId;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException;
import de.openclassware.elternsprechtag.schulorganisation.domain.DuplicateStammdatumException.Merkmal;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

/**
 * Fulfills the four aggregate repositories of this context through Spring Data JDBC.
 *
 * <p><b>One adapter for four ports</b>, contrary to the usual one-to-one assignment: the four
 * Stammdaten aggregates each lie in exactly one table without child rows, and their translation is
 * four times the same movement — load, map, save. Four classes for that would be four files with
 * identical structure and no decision of their own. The ports stay separate, and that is exactly
 * what matters: every use case still gets only the repository it needs, and if an aggregate later
 * raises a persistence question of its own, it alone moves out of here.
 */
@RequiredArgsConstructor
@Component
class StammdatenPersistenceAdapter implements Lehrkraefte, Klassen, Faecher, Lehrauftraege {

  private final LehrkraftRows lehrkraefte;
  private final KlasseRows klassen;
  private final FachRows faecher;
  private final LehrauftragRows lehrauftraege;

  @Override
  public Optional<Lehrkraft> load(LehrkraftId id) {
    return lehrkraefte.findById(id.value()).map(StammdatenMapper::toAggregate);
  }

  @Override
  public void save(Lehrkraft lehrkraft) {
    saving(() -> lehrkraefte.save(StammdatenMapper.toRow(lehrkraft)));
  }

  @Override
  public Optional<Klasse> load(KlasseId id) {
    return klassen.findById(id.value()).map(StammdatenMapper::toAggregate);
  }

  @Override
  public void save(Klasse klasse) {
    saving(() -> klassen.save(StammdatenMapper.toRow(klasse)));
  }

  @Override
  public Optional<Fach> load(FachId id) {
    return faecher.findById(id.value()).map(StammdatenMapper::toAggregate);
  }

  @Override
  public void save(Fach fach) {
    saving(() -> faecher.save(StammdatenMapper.toRow(fach)));
  }

  @Override
  public Optional<Lehrauftrag> load(LehrauftragId id) {
    return lehrauftraege.findById(id.value()).map(StammdatenMapper::toAggregate);
  }

  @Override
  public void save(Lehrauftrag lehrauftrag) {
    saving(() -> lehrauftraege.save(StammdatenMapper.toRow(lehrauftrag)));
  }

  @Override
  public boolean activeExists(LehrkraftId lehrkraft, KlasseId klasse, FachId fach) {
    return lehrauftraege.existsByLehrkraftIdAndKlasseIdAndFachIdAndStillgelegtFalse(
        lehrkraft.value(), klasse.value(), fach.value());
  }

  /**
   * The uniqueness stands as partial indexes in the database (V6, V13), not in the aggregates. Their
   * violation leaves here as what it means for the Stammdaten, not as a technical exception.
   */
  private static final Map<String, Merkmal> INDEXES =
      Map.of(
          "uq_klassen_name", Merkmal.KLASSE_NAME,
          "uq_faecher_name", Merkmal.FACH_NAME,
          "uq_faecher_short_name", Merkmal.FACH_KUERZEL,
          "uq_lehrer_kuerzel", Merkmal.LEHRKRAFT_KUERZEL,
          "uq_lehrauftrag_lehrkraft_klasse_fach", Merkmal.LEHRAUFTRAG);

  private static void saving(Runnable save) {
    try {
      save.run();
    } catch (DuplicateKeyException e) {
      Merkmal merkmal = INDEXES.get(violatedConstraint(e));
      if (merkmal == null) {
        throw e;
      }
      throw new DuplicateStammdatumException(
          merkmal, "Duplicate " + merkmal + " among the active", e);
    }
  }

  /** The name of the violated index as the driver reports it, or null if it does not say. */
  private static String violatedConstraint(Throwable error) {
    for (Throwable cause = error; cause != null; cause = cause.getCause()) {
      if (cause instanceof PSQLException psql) {
        ServerErrorMessage server = psql.getServerErrorMessage();
        return server == null ? null : server.getConstraint();
      }
    }
    return null;
  }
}
