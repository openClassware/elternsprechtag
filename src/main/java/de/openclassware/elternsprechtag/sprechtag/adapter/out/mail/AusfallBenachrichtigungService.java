package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import com.vaadin.flow.i18n.I18NProvider;
import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import de.openclassware.elternsprechtag.sprechtag.adapter.ZugangsLink;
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
 * Words the Ausfall mail of the bulk action "Lehrkraft fällt aus" (Issue #156) and hands it as a
 * finished {@link Message} to the {@link BenachrichtigungSender} port — mirror image of {@link
 * ErinnerungBenachrichtigungService}. It is triggered through {@link MailBenachrichtigungen}.
 *
 * <p>A bulk action typically hits several Familien; the stornierte Buchungen are therefore grouped
 * per {@link Empfaenger} — a Schüler with two affected Termine gets one mail with two positions,
 * not two mails; siblings at the same address each get one of their own (ADR 0007). The reused
 * receipt query does not filter by status; it therefore also delivers the Buchungen that have just
 * been storniert.
 */
@RequiredArgsConstructor
@Service
@Slf4j
class AusfallBenachrichtigungService {

  private static final Locale LOCALE = Locale.GERMANY;

  private final BuchungQueries buchungQueries;
  private final SprechtagQueries sprechtagQueries;
  private final BenachrichtigungSender sender;
  private final I18NProvider i18n;
  private final ElternsprechtagProperties properties;
  private final ZugangsLink zugangsLink;

  /** An entfallener Termin of this Schüler at this Sprechtag. */
  private record AusfallPosition(LocalTime time, String lehrkraft, String fach) {}

  /**
   * Notifies the Familien of exactly these stornierte Buchungen — one message per Sprechtag,
   * address and Schüler. An empty list of ids or ids that are all unknown lead to no send call and
   * to no error. Best-effort: if the sender fails, the error is logged, reported as {@link
   * ZustellungResult#FEHLGESCHLAGEN} and the other groups are carried on with; if the Sprechtag is
   * missing by now, no message at all comes into being for the group.
   *
   * @return per message sent or failed the Buchungen it carried
   */
  public List<Dispatch> send(List<BuchungId> buchungIds, boolean nachbuchbar) {
    if (buchungIds == null || buchungIds.isEmpty()) {
      return List.of();
    }
    List<ReceiptRow> rows = buchungQueries.receipts(buchungIds);
    if (rows.isEmpty()) {
      return List.of();
    }

    Map<Empfaenger, List<ReceiptRow>> groups = Empfaenger.group(rows);

    // Loaded exactly once per Sprechtag: a bulk action typically concerns many Familien of the same
    // Sprechtag, and the header does not change between two groups.
    Map<UUID, Optional<SprechtagQueries.Header>> headers = new LinkedHashMap<>();
    List<Dispatch> dispatches = new ArrayList<>();
    for (Map.Entry<Empfaenger, List<ReceiptRow>> group : groups.entrySet()) {
      Optional<SprechtagQueries.Header> header =
          headers.computeIfAbsent(
              group.getKey().sprechtagId(),
              id -> sprechtagQueries.header(SprechtagId.of(id)));
      sendTo(group.getKey(), group.getValue(), header, nachbuchbar).ifPresent(dispatches::add);
    }
    return dispatches;
  }

  private Optional<Dispatch> sendTo(
      Empfaenger empfaenger,
      List<ReceiptRow> rows,
      Optional<SprechtagQueries.Header> header,
      boolean nachbuchbar) {
    if (header.isEmpty()) {
      log.warn(
          "Ausfall-Benachrichtigung to {} skipped: Sprechtag no longer found",
          empfaenger.elternEmail());
      return Optional.empty();
    }
    List<BuchungId> buchungen = rows.stream().map(ReceiptRow::buchung).toList();
    try {
      String date = Formats.dateLong(header.get().date());
      String subject =
          i18n.getTranslation("ausfall.mail.subject", LOCALE, header.get().title(), date);
      String text = buildText(header.get(), date, empfaenger, positions(rows), nachbuchbar);
      sender.send(new Message(empfaenger.elternEmail(), subject, text));
      return Optional.of(new Dispatch(buchungen, ZustellungResult.ABGESCHICKT));
    } catch (RuntimeException e) {
      log.warn("Ausfall-Benachrichtigung to {} failed: {}", empfaenger.elternEmail(), e.getMessage());
      return Optional.of(new Dispatch(buchungen, ZustellungResult.FEHLGESCHLAGEN));
    }
  }

  private List<AusfallPosition> positions(List<ReceiptRow> rows) {
    List<AusfallPosition> positions = new ArrayList<>();
    for (ReceiptRow row : rows) {
      positions.add(new AusfallPosition(row.time(), row.lehrkraftName(), row.fach()));
    }
    return positions;
  }

  /**
   * Puts the body text together from the i18n building blocks — mirror image of {@code
   * ErinnerungBenachrichtigungService.buildText}, without location and without Notiz. If the
   * Sprechtag still accepts Buchungen of the Eltern, a paragraph of its own with the Zugangs-Link
   * leads back into the Buchung (Issue #109) — the link alone on one line, so that every mail
   * program makes it clickable. Otherwise the mail only refers to the school as before; the
   * Schulkontakt stands there in both cases.
   */
  private String buildText(
      SprechtagQueries.Header sprechtag,
      String date,
      Empfaenger empfaenger,
      List<AusfallPosition> termine,
      boolean nachbuchbar) {
    List<String> paragraphs = new ArrayList<>();
    paragraphs.add(i18n.getTranslation("ausfall.mail.greeting", LOCALE));
    paragraphs.add(i18n.getTranslation("ausfall.mail.intro", LOCALE, sprechtag.title(), date));
    paragraphs.add(
        i18n.getTranslation(
            "ausfall.mail.schueler", LOCALE, empfaenger.schuelerName(), empfaenger.klasse()));

    List<String> list = new ArrayList<>();
    list.add(i18n.getTranslation("ausfall.mail.termine", LOCALE));
    for (AusfallPosition termin : termine) {
      list.add(
          i18n.getTranslation(
              "ausfall.mail.termin",
              LOCALE,
              Formats.time(termin.time()),
              termin.lehrkraft(),
              termin.fach()));
    }
    paragraphs.add(String.join("\n", list));

    if (nachbuchbar) {
      paragraphs.add(
          i18n.getTranslation(
              "ausfall.mail.nachbuchen", LOCALE, zugangsLink.urlFor(sprechtag.accessToken())));
    }

    paragraphs.add(
        i18n.getTranslation("ausfall.mail.schulkontakt", LOCALE, sprechtag.schulkontakt().trim()));
    paragraphs.add(i18n.getTranslation("ausfall.mail.closing", LOCALE, properties.getSchoolname()));
    return String.join("\n\n", paragraphs);
  }
}
