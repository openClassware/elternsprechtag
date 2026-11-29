package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import com.vaadin.flow.i18n.I18NProvider;
import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.adapter.out.mail.BenachrichtigungSender.Message;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Benachrichtigungen.Dispatch;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries.ReceiptRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.ZustellungResult;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Words the Erinnerung mail before the Sprechtag and hands it as a finished {@link Message} to the
 * {@link BenachrichtigungSender} port — third sibling next to {@link AbsageBenachrichtigungService}
 * and {@link BuchungsbestaetigungService}. It is triggered through {@link MailBenachrichtigungen},
 * after the domain event that {@code SendErinnerungenService} publishes at the end of a scheduler
 * run.
 *
 * <p>A run typically reminds several Familien at several Sprechtage in one go; the Buchungen are
 * therefore first grouped per {@link Empfaenger} — a Schüler with several Termine at the same
 * Sprechtag gets one mail, not one per Termin; siblings at the same address each get one of their
 * own (ADR 0007).
 */
@RequiredArgsConstructor
@Service
@Slf4j
class ErinnerungBenachrichtigungService {

  private static final Locale LOCALE = Locale.GERMANY;

  private final BuchungQueries buchungQueries;
  private final SprechtagQueries sprechtagQueries;
  private final BenachrichtigungSender sender;
  private final I18NProvider i18n;
  private final ElternsprechtagProperties properties;

  /** A Termin of this Schüler at this Sprechtag that is being reminded of. */
  private record ErinnerungPosition(LocalTime time, String lehrkraft, String fach) {}

  /**
   * Reminds the Familien of exactly these Buchungen — one message per Sprechtag, address and
   * Schüler. An empty list of ids or ids that are all unknown lead to no send call and to no error.
   * The dispatch is best-effort: if the sender fails, the error is logged, reported as {@link
   * ZustellungResult#FEHLGESCHLAGEN} and the other groups are carried on with; if the Sprechtag is
   * missing by now, no message at all comes into being for the group.
   *
   * @return per message sent or failed the Buchungen it carried
   */
  public List<Dispatch> send(List<BuchungId> buchungIds) {
    if (buchungIds == null || buchungIds.isEmpty()) {
      return List.of();
    }
    List<ReceiptRow> rows = buchungQueries.receipts(buchungIds);
    if (rows.isEmpty()) {
      return List.of();
    }

    Map<Empfaenger, List<ReceiptRow>> groups = Empfaenger.group(rows);

    // Loaded exactly once per Sprechtag: a run typically reminds many Familien of the same
    // Sprechtag, and the header does not change between two groups.
    Map<UUID, Optional<SprechtagQueries.Header>> headers = new LinkedHashMap<>();
    List<Dispatch> dispatches = new ArrayList<>();
    for (Map.Entry<Empfaenger, List<ReceiptRow>> group : groups.entrySet()) {
      Optional<SprechtagQueries.Header> header =
          headers.computeIfAbsent(
              group.getKey().sprechtagId(),
              id -> sprechtagQueries.header(SprechtagId.of(id)));
      sendTo(group.getKey(), group.getValue(), header).ifPresent(dispatches::add);
    }
    return dispatches;
  }

  private Optional<Dispatch> sendTo(
      Empfaenger empfaenger, List<ReceiptRow> rows, Optional<SprechtagQueries.Header> header) {
    if (header.isEmpty()) {
      log.warn("Erinnerung to {} skipped: Sprechtag no longer found", empfaenger.elternEmail());
      return Optional.empty();
    }
    List<BuchungId> buchungen = rows.stream().map(ReceiptRow::buchung).toList();
    try {
      String date = Formats.dateLong(header.get().date());
      String subject =
          i18n.getTranslation("erinnerung.mail.subject", LOCALE, header.get().title(), date);
      String text = buildText(header.get(), date, empfaenger, positions(rows));
      sender.send(new Message(empfaenger.elternEmail(), subject, text));
      return Optional.of(new Dispatch(buchungen, ZustellungResult.ABGESCHICKT));
    } catch (RuntimeException e) {
      log.warn("Erinnerung to {} failed: {}", empfaenger.elternEmail(), e.getMessage());
      return Optional.of(new Dispatch(buchungen, ZustellungResult.FEHLGESCHLAGEN));
    }
  }

  private List<ErinnerungPosition> positions(List<ReceiptRow> rows) {
    List<ErinnerungPosition> positions = new ArrayList<>();
    for (ReceiptRow row : rows) {
      positions.add(new ErinnerungPosition(row.time(), row.lehrkraftName(), row.fach()));
    }
    return positions;
  }

  /**
   * Puts the body text together from the i18n building blocks — mirror image of {@code
   * BuchungsbestaetigungService.buildText}, without a Notiz: the Erinnerung only sums up what is
   * already confirmed.
   */
  private String buildText(
      SprechtagQueries.Header sprechtag,
      String date,
      Empfaenger empfaenger,
      List<ErinnerungPosition> termine) {
    List<String> paragraphs = new ArrayList<>();
    paragraphs.add(i18n.getTranslation("erinnerung.mail.greeting", LOCALE));
    paragraphs.add(i18n.getTranslation("erinnerung.mail.intro", LOCALE, sprechtag.title(), date));

    List<String> header = new ArrayList<>();
    header.add(i18n.getTranslation("erinnerung.mail.sprechtag", LOCALE, sprechtag.title(), date));
    if (hasContent(sprechtag.location())) {
      header.add(
          i18n.getTranslation("erinnerung.mail.location", LOCALE, sprechtag.location().trim()));
    }
    header.add(
        i18n.getTranslation(
            "erinnerung.mail.schueler", LOCALE, empfaenger.schuelerName(), empfaenger.klasse()));
    paragraphs.add(String.join("\n", header));

    List<String> list = new ArrayList<>();
    list.add(i18n.getTranslation("erinnerung.mail.termine", LOCALE));
    for (ErinnerungPosition termin : termine) {
      list.add(
          i18n.getTranslation(
              "erinnerung.mail.termin",
              LOCALE,
              Formats.time(termin.time()),
              termin.lehrkraft(),
              termin.fach()));
    }
    paragraphs.add(String.join("\n", list));

    paragraphs.add(
        i18n.getTranslation(
            "erinnerung.mail.schulkontakt", LOCALE, sprechtag.schulkontakt().trim()));
    paragraphs.add(i18n.getTranslation("erinnerung.mail.closing", LOCALE, properties.getSchoolname()));
    return String.join("\n\n", paragraphs);
  }

  private static boolean hasContent(String value) {
    return value != null && !value.isBlank();
  }
}
