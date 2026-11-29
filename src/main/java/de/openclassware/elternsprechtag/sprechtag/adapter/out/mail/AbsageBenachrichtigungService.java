package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import com.vaadin.flow.i18n.I18NProvider;
import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.Benachrichtigungen.Dispatch;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.SprechtagQueries;
import de.openclassware.elternsprechtag.sprechtag.adapter.out.mail.BenachrichtigungSender.Message;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.BuchungQueries.ReceiptRow;
import de.openclassware.elternsprechtag.sprechtag.domain.BuchungId;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagId;
import de.openclassware.elternsprechtag.sprechtag.domain.ZustellungResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * On the Absage of a Sprechtag, determines the Eltern to be notified, words the Absage mail and
 * hands one finished {@link Message} per {@link Empfaenger} — one Schüler at one address (ADR 0007)
 * — to the {@link BenachrichtigungSender} port. The core method is synchronous and verifiable
 * without real SMTP; it is triggered through {@link MailBenachrichtigungen}.
 */
@RequiredArgsConstructor
@Service
@Slf4j
class AbsageBenachrichtigungService {

  private static final Locale LOCALE = Locale.GERMANY;

  private final SprechtagQueries sprechtagQueries;
  private final BuchungQueries buchungQueries;
  private final BenachrichtigungSender sender;
  private final I18NProvider i18n;
  private final ElternsprechtagProperties properties;

  /**
   * Notifies all Eltern with an active Buchung at this Sprechtag of the Absage — exactly once per
   * Schüler at an address. That way the Stellvertreteradresse of the school, too, gets a mail of
   * its own per Schüler and can call the Familien individually (Issue #148). If the Sprechtag does
   * not exist or there is no active Buchung, nothing happens (no send call, no error, empty
   * result). The dispatch is best-effort: if the sender fails for an Empfänger, the error is logged
   * by {@code log.warn}, reported as {@link ZustellungResult#FEHLGESCHLAGEN} and the others are
   * carried on with. Subject and text come from {@code vaadin-i18n/translations.properties}
   * (directly through the {@link I18NProvider}, because the dispatch runs without a Vaadin {@code
   * UI} context), date and time from {@link Formats}.
   *
   * <p>Deliberately <b>without</b> a {@code @Transactional} of its own: the two queries are each
   * complete in themselves, and the dispatch should not hold a database connection while it waits
   * for the mail server.
   *
   * @return one message per Empfänger together with the Buchungen it carries — several if
   *     Buchungen exist for the Schüler with several Lehrkräfte
   */
  public List<Dispatch> send(SprechtagId sprechtagId) {
    Optional<SprechtagQueries.Header> found = sprechtagQueries.header(sprechtagId);
    if (found.isEmpty()) {
      return List.of();
    }
    SprechtagQueries.Header sprechtag = found.get();

    // Without an Empfänger no wording either — keeps the promise "without a Buchung nothing
    // happens".
    List<Dispatch> dispatches = new ArrayList<>();
    for (Map.Entry<Empfaenger, List<ReceiptRow>> group :
        Empfaenger.group(buchungQueries.activeReceipts(sprechtagId)).entrySet()) {
      List<BuchungId> buchungen = group.getValue().stream().map(ReceiptRow::buchung).toList();
      dispatches.add(new Dispatch(buchungen, sendTo(sprechtag, group.getKey(), group.getValue())));
    }
    return dispatches;
  }

  private ZustellungResult sendTo(
      SprechtagQueries.Header sprechtag, Empfaenger empfaenger, List<ReceiptRow> rows) {
    try {
      String date = Formats.dateLong(sprechtag.date());
      String subject = i18n.getTranslation("absage.mail.subject", LOCALE, sprechtag.title(), date);
      sender.send(
          new Message(
              empfaenger.elternEmail(), subject, buildText(sprechtag, date, empfaenger, rows)));
      return ZustellungResult.ABGESCHICKT;
    } catch (RuntimeException e) {
      // Best-effort: individual errors (rejected address, missing text building block) do not stop
      // the dispatch to the others.
      log.warn(
          "Absage-Benachrichtigung to {} failed: {}", empfaenger.elternEmail(), e.getMessage());
      return ZustellungResult.FEHLGESCHLAGEN;
    }
  }

  /**
   * Puts the body text together from the i18n building blocks — mirror image of {@code
   * AusfallBenachrichtigungService.buildText}, without a link for the Nachbuchen (there is nothing
   * left to buchen) and without a Notiz (the conversation does not take place). The Schulkontakt is
   * mandatory at the Sprechtag from the Entwurf on and therefore always present.
   */
  private String buildText(
      SprechtagQueries.Header sprechtag,
      String date,
      Empfaenger empfaenger,
      List<ReceiptRow> rows) {
    List<String> paragraphs = new ArrayList<>();
    paragraphs.add(i18n.getTranslation("absage.mail.greeting", LOCALE));
    paragraphs.add(i18n.getTranslation("absage.mail.intro", LOCALE, sprechtag.title(), date));
    paragraphs.add(
        i18n.getTranslation(
            "absage.mail.schueler", LOCALE, empfaenger.schuelerName(), empfaenger.klasse()));

    List<String> list = new ArrayList<>();
    list.add(i18n.getTranslation("absage.mail.termine", LOCALE));
    for (ReceiptRow row : rows) {
      list.add(
          i18n.getTranslation(
              "absage.mail.termin",
              LOCALE,
              Formats.time(row.time()),
              row.lehrkraftName(),
              row.fach()));
    }
    paragraphs.add(String.join("\n", list));

    paragraphs.add(
        i18n.getTranslation(
            "absage.mail.schulkontakt", LOCALE, sprechtag.schulkontakt().trim()));
    paragraphs.add(i18n.getTranslation("absage.mail.closing", LOCALE, properties.getSchoolname()));
    return String.join("\n\n", paragraphs);
  }
}
