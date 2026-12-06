package de.openclassware.elternsprechtag.sprechtag.adapter.out.persistence;

import de.openclassware.elternsprechtag.sprechtag.application.port.out.TerminQueries;
import de.openclassware.elternsprechtag.sprechtag.domain.LehrkraftId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.TerminId;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The read side of the Termine: one statement instead of roughly 600 aggregate loads (ADR 0003).
 *
 * <p>"Buchbar" is derived here — from the availability and the existence of an active Buchung,
 * exactly as {@code Termin.isBuchbar()} does in the aggregate. There is no column for it, and there
 * should not be one either: two truths for one fact were the reason to abolish {@code
 * TerminStatusEnum}.
 */
@RequiredArgsConstructor
@Component
class TerminQueriesJdbcAdapter implements TerminQueries {

  private static final String SLOTS =
      """
      select t.id        as termin_id,
             t.lehrer_id as lehrer_id,
             t.startzeit as startzeit,
             (t.verfuegbarkeit = 'VERFUEGBAR'
              and not exists (select 1
                                from buchungen b
                               where b.termin_id = t.id
                                 and b.status = 'ZUGESAGT')) as buchbar
        from termin t
       where t.sprechtag_id = :sprechtagId
       order by t.startzeit
      """;

  /**
   * Without a Buchung no key — otherwise every buchbarer Slot would count in as "[null,null,null]".
   */
  private static final String AUSFALL_SLOTS =
      """
      select t.id              as termin_id,
             t.startzeit        as startzeit,
             t.verfuegbarkeit   as verfuegbarkeit,
             b.schueler_name    as schueler_name,
             b.eltern_name      as eltern_name,
             b.eltern_email     as eltern_email,
             case when b.id is null then null else %s end as empfaenger_schluessel
        from termin t
        left join buchungen b on b.termin_id = t.id and b.status = 'ZUGESAGT'
       where t.sprechtag_id = :sprechtagId
         and t.lehrer_id = :lehrkraftId
       order by t.startzeit
      """
          .formatted(EmpfaengerKey.AS_TEXT);

  private static final String ENTFALLENE_BY_LEHRKRAFT =
      """
      select t.lehrer_id as lehrer_id,
             count(*)    as anzahl
        from termin t
       where t.sprechtag_id = :sprechtagId
         and t.verfuegbarkeit = 'ENTFAELLT'
       group by t.lehrer_id
      """;

  /**
   * At most one Buchung that holds per Termin — the aggregate ensures that, the left join relies on
   * it.
   */
  private static final String TAGESPLAN =
      """
      select t.lehrer_id         as lehrer_id,
             t.startzeit         as startzeit,
             b.id                as buchung_id,
             b.lehrkraft_name    as lehrkraft_name,
             b.lehrkraft_kuerzel as lehrkraft_kuerzel,
             b.schueler_name     as schueler_name,
             b.klasse_name       as klasse_name,
             b.fach_name         as fach_name,
             b.eltern_name       as eltern_name,
             b.notiz             as notiz,
             b.anonymisiert_am   as anonymisiert_am
        from termin t
        left join buchungen b on b.termin_id = t.id and b.status = 'ZUGESAGT'
       where t.sprechtag_id = :sprechtagId
         and t.verfuegbarkeit = 'VERFUEGBAR'
       order by t.startzeit
      """;

  private static final String WITH_BUCHUNGEN =
      """
      select t.id
        from termin t
       where t.sprechtag_id = :sprechtagId
         and exists (select 1 from buchungen b where b.termin_id = t.id)
      """;

  private final NamedParameterJdbcTemplate jdbc;

  @Override
  public List<SlotRow> slots(SprechtagId sprechtag) {
    return jdbc.query(
        SLOTS,
        Map.of("sprechtagId", sprechtag.value()),
        (rs, row) ->
            new SlotRow(
                rs.getObject("termin_id", java.util.UUID.class),
                rs.getObject("lehrer_id", java.util.UUID.class),
                rs.getTimestamp("startzeit").toLocalDateTime().toLocalTime(),
                rs.getBoolean("buchbar")));
  }

  @Override
  public List<AusfallRow> ausfallSlots(SprechtagId sprechtag, LehrkraftId lehrkraft) {
    return jdbc.query(
        AUSFALL_SLOTS,
        Map.of("sprechtagId", sprechtag.value(), "lehrkraftId", lehrkraft.value()),
        (rs, row) -> {
          String availability = rs.getString("verfuegbarkeit");
          String elternEmail = rs.getString("eltern_email");
          AusfallSlotState state =
              "ENTFAELLT".equals(availability)
                  ? AusfallSlotState.ENTFALLEN
                  : elternEmail != null ? AusfallSlotState.VERGEBEN : AusfallSlotState.BUCHBAR;
          return new AusfallRow(
              rs.getObject("termin_id", java.util.UUID.class),
              rs.getTimestamp("startzeit").toLocalDateTime().toLocalTime(),
              state,
              rs.getString("schueler_name"),
              rs.getString("eltern_name"),
              rs.getString("empfaenger_schluessel"));
        });
  }

  @Override
  public List<EntfallenRow> entfalleneByLehrkraft(SprechtagId sprechtag) {
    return jdbc.query(
        ENTFALLENE_BY_LEHRKRAFT,
        Map.of("sprechtagId", sprechtag.value()),
        (rs, row) ->
            new EntfallenRow(
                rs.getObject("lehrer_id", java.util.UUID.class), rs.getInt("anzahl")));
  }

  @Override
  public List<TagesplanRow> tagesplan(SprechtagId sprechtag) {
    return jdbc.query(
        TAGESPLAN,
        Map.of("sprechtagId", sprechtag.value()),
        (rs, row) -> {
          java.sql.Timestamp anonymisiertAm = rs.getTimestamp("anonymisiert_am");
          return new TagesplanRow(
              rs.getObject("lehrer_id", java.util.UUID.class),
              rs.getTimestamp("startzeit").toLocalDateTime().toLocalTime(),
              rs.getObject("buchung_id") != null,
              rs.getString("lehrkraft_name"),
              rs.getString("lehrkraft_kuerzel"),
              rs.getString("schueler_name"),
              rs.getString("klasse_name"),
              rs.getString("fach_name"),
              rs.getString("eltern_name"),
              rs.getString("notiz"),
              anonymisiertAm == null ? null : anonymisiertAm.toLocalDateTime());
        });
  }

  @Override
  public java.util.Set<LehrkraftId> lehrkraefteWithTermine(SprechtagId sprechtag) {
    return new java.util.LinkedHashSet<>(
        jdbc.query(
            "select distinct lehrer_id from termin where sprechtag_id = :sprechtagId",
            Map.of("sprechtagId", sprechtag.value()),
            (rs, row) -> LehrkraftId.of(rs.getObject("lehrer_id", java.util.UUID.class))));
  }

  @Override
  public List<TerminId> withBuchungen(SprechtagId sprechtag) {
    return jdbc.query(
        WITH_BUCHUNGEN,
        Map.of("sprechtagId", sprechtag.value()),
        (rs, row) -> TerminId.of(rs.getObject("id", java.util.UUID.class)));
  }
}
