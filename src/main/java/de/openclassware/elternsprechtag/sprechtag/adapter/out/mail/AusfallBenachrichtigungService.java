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
 * Formuliert die Ausfall-Mail der Sammelaktion „Lehrkraft fällt aus" (Issue #156) und übergibt sie
 * als fertige {@link Message} an den {@link BenachrichtigungSender}-Port — Spiegelbild von
 * {@link ErinnerungBenachrichtigungService}. Ausgelöst wird sie über {@link MailBenachrichtigungen}.
 *
 * <p>Eine Sammelaktion trifft typischerweise mehrere Familien; die stornierten Buchungen werden
 * deshalb je {@link Empfaenger} gruppiert — ein Kind mit zwei betroffenen Terminen bekommt eine Mail
 * mit zwei Positionen, nicht zwei Mails; Geschwister an derselben Adresse je eine eigene (ADR 0007).
 * Die wiederverwendete Beleg-Query filtert nicht nach Status; sie liefert deshalb auch die gerade
 * stornierten Buchungen.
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

  /** Ein entfallener Termin dieses Kindes an diesem Sprechtag. */
  private record AusfallPosition(LocalTime time, String lehrkraft, String fach) {}

  /**
   * Benachrichtigt die Familien genau dieser stornierten Buchungen — je Sprechtag, Adresse und Kind
   * eine Nachricht. Eine leere Id-Liste oder durchweg unbekannte Ids führen zu keinem Sende-Aufruf und
   * zu keinem Fehler. Best-effort: Scheitert der Sender, wird der Fehler protokolliert, als
   * {@link ZustellungResult#FEHLGESCHLAGEN} gemeldet und mit den übrigen Gruppen fortgefahren; fehlt
   * der Sprechtag inzwischen, entsteht für die Gruppe gar keine Nachricht.
   *
   * @return je verschickter oder gescheiterter Nachricht die Buchungen, die sie trug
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

    // Je Sprechtag genau einmal geladen: Eine Sammelaktion betrifft typischerweise viele Familien
    // desselben Sprechtags, und der Kopf ändert sich nicht zwischen zwei Gruppen.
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
          "Ausfall-Benachrichtigung an {} übersprungen: Sprechtag nicht mehr gefunden",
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
      log.warn("Ausfall-Benachrichtigung an {} fehlgeschlagen: {}", empfaenger.elternEmail(), e.getMessage());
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
   * Setzt den Fließtext aus den i18n-Bausteinen zusammen — Spiegelbild von
   * {@code ErinnerungBenachrichtigungService.buildText}, ohne Ort und ohne Notiz. Nimmt der
   * Sprechtag noch Elternbuchungen an, führt ein eigener Absatz mit dem Elternlink zurück in die
   * Buchung (Issue #109) — der Link allein auf einer Zeile, damit jedes Mailprogramm ihn klickbar
   * macht. Sonst verweist die Mail wie bisher nur an die Schule; der Schulkontakt steht in beiden
   * Fällen.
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
              "ausfall.mail.termin", LOCALE, Formats.time(termin.time()), termin.lehrkraft(), termin.fach()));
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
