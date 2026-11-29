package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import com.vaadin.flow.i18n.I18NProvider;
import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import de.openclassware.elternsprechtag.sprechtag.adapter.out.mail.BenachrichtigungSender.Message;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Benachrichtigungen.Dispatch;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries.ReceiptRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.domain.Reason;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.ZustellungResult;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * After a Buchungsvorgang, words the Buchungsbestätigung mail and hands it as a finished {@link
 * Message} to the {@link BenachrichtigungSender} port — mirror image of {@link
 * AbsageBenachrichtigungService}. The mail is a pure receipt: it contains no action whatsoever, in
 * particular no Storno link. The core method is synchronous and verifiable without real SMTP; it is
 * triggered through {@link MailBenachrichtigungen}.
 */
@RequiredArgsConstructor
@Service
@Slf4j
class BuchungsbestaetigungService {

  private static final Locale LOCALE = Locale.GERMANY;

  private final BuchungQueries buchungQueries;
  private final SprechtagQueries sprechtagQueries;
  private final BenachrichtigungSender sender;
  private final I18NProvider i18n;
  private final ElternsprechtagProperties properties;

  /**
   * A confirmed Termin of the Buchungsvorgang: when, with whom, in which Fach — and the Notiz that
   * is meant for exactly this Lehrkraft. {@code notiz} may be {@code null}, then the Notiz line is
   * omitted.
   */
  record TerminPosition(LocalTime time, String lehrkraft, String fach, String notiz) {}

  /**
   * The complete receipt of one submit. Empfänger and header data are derived from the loaded
   * Buchungen, not taken over from the request. {@code location} may be {@code null} — then the
   * location section is omitted; {@code schulkontakt} is mandatory at the Sprechtag.
   */
  record Buchungsbestaetigung(
      String empfaenger,
      String sprechtagTitle,
      LocalDate date,
      String location,
      String schulkontakt,
      String schuelerName,
      String klasse,
      List<TerminPosition> termine) {}

  /**
   * Confirms exactly the Buchungen of this submit with <b>one</b> message to the address stored
   * there. An empty list of ids or ids that are all unknown lead to no send call and to no error.
   * The dispatch is best-effort: if the sender fails, the error is logged by {@code log.warn} and
   * reported as {@link ZustellungResult#FEHLGESCHLAGEN} — the Buchung stays valid, there is no
   * retry. If the Sprechtag has disappeared by now, no message at all comes into being. Subject and
   * text come from {@code vaadin-i18n/translations.properties} (directly through the {@link
   * I18NProvider}, because the dispatch runs without a Vaadin {@code UI} context), date and time
   * from {@link Formats}.
   *
   * <p>Deliberately <b>without</b> a {@code @Transactional} of its own: the two queries are each
   * complete in themselves. That way the dispatch holds no DB connection — a hanging SMTP server
   * (JavaMail waits indefinitely by default) could otherwise block one connection of the pool per
   * Buchung and exhaust the pool, while the dispatch runs here on <em>every</em> Buchung.
   *
   * <p>That the ids still hold at all after the commit is due to the domain assigning them itself
   * and a renewed save of the Termin aggregate not changing them (ADR 0004).
   *
   * @param reason chooses the introductory building block — an Umbuchen lists only the one
   *     changed Termin, not the complete Buchungsvorgang, and the standard text would be misleading
   *     here
   * @return the one message together with the Buchungen it carried — or nothing if none came
   *     into being
   */
  public List<Dispatch> send(List<BuchungId> buchungIds, Reason reason) {
    if (buchungIds == null || buchungIds.isEmpty()) {
      return List.of();
    }
    // The query already sorts by start time; the mail thereby lists chronologically.
    List<ReceiptRow> rows = buchungQueries.receipts(buchungIds);
    if (rows.isEmpty()) {
      // Unknown ids (for instance after a deletion in the meantime): nothing to confirm, no error.
      return List.of();
    }
    ReceiptRow first = rows.get(0);
    Optional<SprechtagQueries.Header> header =
        sprechtagQueries.header(SprechtagId.of(first.sprechtagId()));
    if (header.isEmpty()) {
      log.warn(
          "Buchungsbestätigung to {} skipped: Sprechtag no longer found",
          first.elternEmail());
      return List.of();
    }

    List<BuchungId> buchungen = rows.stream().map(ReceiptRow::buchung).toList();
    try {
      Buchungsbestaetigung buchungsbestaetigung = toBuchungsbestaetigung(rows, header.get());
      String subject =
          i18n.getTranslation(
              "buchung.mail.subject",
              LOCALE,
              buchungsbestaetigung.sprechtagTitle(),
              Formats.dateLong(buchungsbestaetigung.date()));
      sender.send(
          new Message(
              buchungsbestaetigung.empfaenger(),
              subject,
              buildText(buchungsbestaetigung, reason)));
      return List.of(new Dispatch(buchungen, ZustellungResult.ABGESCHICKT));
    } catch (RuntimeException e) {
      // Best-effort: neither a delivery problem nor an error while wording (missing text building
      // block) may devalue the committed Buchung or escape from the @Async thread as an unhandled
      // exception. But the Familie has not got the Buchungsbestätigung.
      log.warn("Buchungsbestätigung to {} failed: {}", first.elternEmail(), e.getMessage());
      return List.of(new Dispatch(buchungen, ZustellungResult.FEHLGESCHLAGEN));
    }
  }

  /**
   * Puts receipt rows and Sprechtag header together into the record. All Buchungen of a
   * Buchungsvorgang share address, Schüler and Sprechtag; they are derived from the first row. The
   * header comes from a second port — no join across the boundary of the aggregates.
   */
  private Buchungsbestaetigung toBuchungsbestaetigung(
      List<ReceiptRow> rows, SprechtagQueries.Header header) {
    ReceiptRow first = rows.get(0);
    List<TerminPosition> termine = new ArrayList<>();
    for (ReceiptRow row : rows) {
      termine.add(
          new TerminPosition(row.time(), row.lehrkraftName(), row.fach(), row.notiz()));
    }

    return new Buchungsbestaetigung(
        first.elternEmail(),
        header.title(),
        header.date(),
        header.location(),
        header.schulkontakt(),
        first.schuelerName(),
        first.klasse(),
        termine);
  }

  /**
   * Puts the body text together from the i18n building blocks. The list of Termine can be of any
   * length, so the text is not a single format string as with the Absage. The location section is
   * omitted completely if nothing is stored — no empty line, no empty heading; the Schulkontakt is
   * mandatory and therefore always included. The Notiz stands indented under the line of its
   * Termin; a Termin without a Notiz stays on one line.
   */
  private String buildText(Buchungsbestaetigung b, Reason reason) {
    List<String> paragraphs = new ArrayList<>();
    paragraphs.add(i18n.getTranslation("buchung.mail.greeting", LOCALE));
    // An Umbuchen carries only the one changed Termin, not the complete Buchungsvorgang — the
    // standard text would make a Familie with several Termine believe the others were gone.
    String introKey =
        reason == Reason.UMBUCHUNG ? "buchung.mail.intro.umgebucht" : "buchung.mail.intro";
    paragraphs.add(i18n.getTranslation(introKey, LOCALE));

    List<String> header = new ArrayList<>();
    header.add(
        i18n.getTranslation(
            "buchung.mail.sprechtag", LOCALE, b.sprechtagTitle(), Formats.dateLong(b.date())));
    if (hasContent(b.location())) {
      header.add(i18n.getTranslation("buchung.mail.location", LOCALE, b.location().trim()));
    }
    header.add(i18n.getTranslation("buchung.mail.schueler", LOCALE, b.schuelerName(), b.klasse()));
    paragraphs.add(String.join("\n", header));

    List<String> list = new ArrayList<>();
    list.add(i18n.getTranslation("buchung.mail.termine", LOCALE));
    for (TerminPosition termin : b.termine()) {
      list.add(
          i18n.getTranslation(
              "buchung.mail.termin",
              LOCALE,
              Formats.time(termin.time()),
              termin.lehrkraft(),
              termin.fach()));
      if (hasContent(termin.notiz())) {
        list.add(i18n.getTranslation("buchung.mail.notiz", LOCALE, termin.notiz().trim()));
      }
    }
    paragraphs.add(String.join("\n", list));

    paragraphs.add(i18n.getTranslation("buchung.mail.notice", LOCALE));
    // A paragraph of its own with a label of its own — the Schulkontakt is free text of several
    // lines and fits into no running sentence. It is mandatory from the Entwurf on, so it cannot be
    // missing here.
    paragraphs.add(
        i18n.getTranslation("buchung.mail.schulkontakt", LOCALE, b.schulkontakt().trim()));
    paragraphs.add(i18n.getTranslation("buchung.mail.closing", LOCALE, properties.getSchoolname()));
    return String.join("\n\n", paragraphs);
  }

  private static boolean hasContent(String value) {
    return value != null && !value.isBlank();
  }
}
