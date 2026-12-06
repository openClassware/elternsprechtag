package de.openclassware.elternsprechtag.schulorganisation.adapter.out.persistence;

import de.openclassware.elternsprechtag.schulorganisation.application.port.out.StammdatenQueries;
import java.sql.Types;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The read path: handwritten SQL over the Stammdaten tables, past the aggregates (ADR 0004).
 *
 * <p>The joins here all run <b>inside</b> this context — Lehrauftrag, Lehrkraft, Klasse and Fach
 * all lie in it. Nothing joins across the context boundary; whatever the Sprechtag needs in
 * addition it puts together in Java (ADR 0003).
 */
@RequiredArgsConstructor
@Component
class StammdatenQueriesJdbcAdapter implements StammdatenQueries {

  private static final String LEHRAUFTRAG =
      """
      select la.id        as id,
             la.lehrer_id as lehrer_id,
             l.kuerzel    as kuerzel,
             l.vorname    as vorname,
             l.nachname   as nachname,
             k.name       as klasse_name,
             f.name       as fach_name
        from lehrauftrag la
        join lehrer  l on l.id = la.lehrer_id
        join klassen k on k.id = la.klasse_id
        join faecher f on f.id = la.fach_id
      """;

  private static final String BY_ID = LEHRAUFTRAG + " where la.id = :id";

  /**
   * Stillgelegt means: takes part in nothing new any more. The condition applies to all four
   * records involved — a stillgelegte Lehrkraft is not selectable even if their Lehrauftrag is
   * still active.
   */
  private static final String BY_KLASSE =
      LEHRAUFTRAG
          + """
           where la.klasse_id = :klasseId
             and not la.stillgelegt
             and not l.stillgelegt
             and not k.stillgelegt
             and not f.stillgelegt
           order by f.name
          """;

  private static final String KLASSEN =
      """
      select id, name
        from klassen
      """;

  private static final String ACTIVE_KLASSEN = KLASSEN + " where not stillgelegt order by name";

  private static final String ALL_KLASSEN = KLASSEN + " order by name";

  private static final RowMapper<KlasseData> KLASSE_MAPPER =
      (rs, row) -> new KlasseData(rs.getObject("id", UUID.class), rs.getString("name"));

  private static final RowMapper<LehrauftragData> LEHRAUFTRAG_MAPPER =
      (rs, row) ->
          new LehrauftragData(
              rs.getObject("id", UUID.class),
              rs.getObject("lehrer_id", UUID.class),
              rs.getString("kuerzel"),
              rs.getString("vorname"),
              rs.getString("nachname"),
              rs.getString("klasse_name"),
              rs.getString("fach_name"));

  private final NamedParameterJdbcTemplate jdbc;

  @Override
  public List<LehrauftragData> lehrauftraegeByKlasse(UUID klasseId) {
    return jdbc.query(BY_KLASSE, Map.of("klasseId", klasseId), LEHRAUFTRAG_MAPPER);
  }

  @Override
  public Optional<LehrauftragData> lehrauftrag(UUID lehrauftragId) {
    return jdbc.query(BY_ID, Map.of("id", lehrauftragId), LEHRAUFTRAG_MAPPER).stream().findFirst();
  }

  @Override
  public List<KlasseData> activeKlassen() {
    return jdbc.query(ACTIVE_KLASSEN, Map.of(), KLASSE_MAPPER);
  }

  @Override
  public List<KlasseData> allKlassen() {
    return jdbc.query(ALL_KLASSEN, Map.of(), KLASSE_MAPPER);
  }

  private static final String SEARCH_KLASSEN =
      """
      select id, name, stillgelegt
        from klassen
       where (:includeStillgelegt or not stillgelegt)
         and lower(name) like :pattern escape '\\'
       order by lower(name), name
      """;

  @Override
  public List<KlasseListData> searchKlassen(String search, boolean includeStillgelegt) {
    return jdbc.query(
        SEARCH_KLASSEN,
        Map.of("includeStillgelegt", includeStillgelegt, "pattern", containing(search)),
        (rs, row) ->
            new KlasseListData(
                rs.getObject("id", UUID.class), rs.getString("name"), rs.getBoolean("stillgelegt")));
  }

  private static final String SEARCH_FAECHER =
      """
      select id, name, short_name, stillgelegt
        from faecher
       where (:includeStillgelegt or not stillgelegt)
         and (lower(name) like :pattern escape '\\'
              or lower(short_name) like :pattern escape '\\')
       order by lower(name), name
      """;

  @Override
  public List<FachListData> searchFaecher(String search, boolean includeStillgelegt) {
    return jdbc.query(
        SEARCH_FAECHER,
        Map.of("includeStillgelegt", includeStillgelegt, "pattern", containing(search)),
        (rs, row) ->
            new FachListData(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                rs.getString("short_name"),
                rs.getBoolean("stillgelegt")));
  }

  /**
   * The Gesamtliste: stillgelegt Lehrkraft, Klasse or Fach only become flags, no conditions. The
   * search also matches "first last" and "last first" so that a full name finds the Lehrkraft.
   */
  private static final String SEARCH_LEHRAUFTRAEGE =
      """
      select la.id           as id,
             k.name          as klasse_name,
             f.name          as fach_name,
             l.kuerzel       as kuerzel,
             l.vorname       as vorname,
             l.nachname      as nachname,
             la.stillgelegt  as stillgelegt,
             l.stillgelegt   as lehrkraft_stillgelegt,
             k.stillgelegt   as klasse_stillgelegt,
             f.stillgelegt   as fach_stillgelegt
        from lehrauftrag la
        join lehrer  l on l.id = la.lehrer_id
        join klassen k on k.id = la.klasse_id
        join faecher f on f.id = la.fach_id
       where (:includeStillgelegt or not la.stillgelegt)
         and (cast(:klasseId as uuid) is null or la.klasse_id = cast(:klasseId as uuid))
         and (cast(:fachId as uuid) is null or la.fach_id = cast(:fachId as uuid))
         and (lower(l.kuerzel) like :pattern escape '\\'
              or lower(l.vorname || ' ' || l.nachname) like :pattern escape '\\'
              or lower(l.nachname || ' ' || l.vorname) like :pattern escape '\\'
              or lower(k.name) like :pattern escape '\\'
              or lower(f.name) like :pattern escape '\\'
              or lower(f.short_name) like :pattern escape '\\')
       order by lower(k.name), k.name, lower(f.name), f.name, lower(l.nachname), lower(l.vorname),
                la.id
      """;

  @Override
  public List<LehrauftragListData> searchLehrauftraege(
      String search, UUID klasseId, UUID fachId, boolean includeStillgelegt) {
    var parameters = new MapSqlParameterSource();
    parameters.addValue("includeStillgelegt", includeStillgelegt);
    parameters.addValue("klasseId", klasseId, Types.OTHER);
    parameters.addValue("fachId", fachId, Types.OTHER);
    parameters.addValue("pattern", containing(search));
    return jdbc.query(
        SEARCH_LEHRAUFTRAEGE,
        parameters,
        (rs, row) ->
            new LehrauftragListData(
                rs.getObject("id", UUID.class),
                rs.getString("klasse_name"),
                rs.getString("fach_name"),
                rs.getString("kuerzel"),
                rs.getString("vorname"),
                rs.getString("nachname"),
                rs.getBoolean("stillgelegt"),
                rs.getBoolean("lehrkraft_stillgelegt"),
                rs.getBoolean("klasse_stillgelegt"),
                rs.getBoolean("fach_stillgelegt")));
  }

  private static final String LEHRKRAFT_COLUMNS =
      "select id, vorname, nachname, kuerzel, stillgelegt from lehrer";

  private static final String SEARCH_LEHRKRAEFTE =
      LEHRKRAFT_COLUMNS
          + """

           where (:includeStillgelegt or not stillgelegt)
             and (lower(kuerzel) like :pattern escape '\\'
                  or lower(vorname) like :pattern escape '\\'
                  or lower(nachname) like :pattern escape '\\')
           order by lower(nachname), lower(vorname), lower(kuerzel)
          """;

  private static final RowMapper<LehrkraftListData> LEHRKRAFT_LIST_MAPPER =
      (rs, row) ->
          new LehrkraftListData(
              rs.getObject("id", UUID.class),
              rs.getString("vorname"),
              rs.getString("nachname"),
              rs.getString("kuerzel"),
              rs.getBoolean("stillgelegt"));

  @Override
  public List<LehrkraftListData> searchLehrkraefte(String search, boolean includeStillgelegt) {
    return jdbc.query(
        SEARCH_LEHRKRAEFTE,
        Map.of("includeStillgelegt", includeStillgelegt, "pattern", containing(search)),
        LEHRKRAFT_LIST_MAPPER);
  }

  @Override
  public Optional<LehrkraftListData> lehrkraft(UUID id) {
    return jdbc
        .query(LEHRKRAFT_COLUMNS + " where id = :id", Map.of("id", id), LEHRKRAFT_LIST_MAPPER)
        .stream()
        .findFirst();
  }

  private static final String LEHRAUFTRAEGE_OF_LEHRKRAFT =
      """
      select la.id as id,
             f.id as fach_id, f.name as fach_name, f.stillgelegt as fach_stillgelegt,
             k.id as klasse_id, k.name as klasse_name, k.stillgelegt as klasse_stillgelegt
        from lehrauftrag la
        join klassen k on k.id = la.klasse_id
        join faecher f on f.id = la.fach_id
       where la.lehrer_id = :lehrkraftId
         and not la.stillgelegt
       order by lower(f.name), f.name, lower(k.name), k.name
      """;

  @Override
  public List<LehrkraftLehrauftragData> lehrauftraegeOfLehrkraft(UUID lehrkraftId) {
    return jdbc.query(
        LEHRAUFTRAEGE_OF_LEHRKRAFT,
        Map.of("lehrkraftId", lehrkraftId),
        (rs, row) ->
            new LehrkraftLehrauftragData(
                rs.getObject("id", UUID.class),
                rs.getObject("fach_id", UUID.class),
                rs.getString("fach_name"),
                rs.getBoolean("fach_stillgelegt"),
                rs.getObject("klasse_id", UUID.class),
                rs.getString("klasse_name"),
                rs.getBoolean("klasse_stillgelegt")));
  }

  /** {@code %text%}, lower case, with {@code \ % _} of the text itself taken literally. */
  private static String containing(String search) {
    String text = search == null ? "" : search.strip().toLowerCase(java.util.Locale.ROOT);
    return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
  }
}
