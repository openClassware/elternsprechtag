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
 * Formuliert die Erinnerungsmail vor dem Sprechtag und übergibt sie als fertige {@link Message}
 * an den {@link BenachrichtigungSender}-Port — drittes Geschwister neben
 * {@link AbsageBenachrichtigungService} und {@link BuchungsbestaetigungService}. Ausgelöst wird sie
 * über {@link MailBenachrichtigungen}, nach dem Ereignis, das {@code SendErinnerungenService} am
 * Ende eines Scheduler-Laufs veröffentlicht.
 *
 * <p>Ein Lauf erinnert typischerweise mehrere Familien an mehreren Sprechtagen in einem Zug; die
 * Buchungen werden deshalb erst je {@link Empfaenger} gruppiert — ein Kind mit mehreren Terminen am
 * selben Sprechtag bekommt eine Mail, keine je Termin; Geschwister an derselben Adresse je eine
 * eigene (ADR 0007).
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

  /** Ein erinnerter Termin dieses Kindes an diesem Sprechtag. */
  private record ErinnerungPosition(LocalTime time, String lehrkraft, String fach) {}

  /**
   * Erinnert die Familien genau dieser Buchungen — je Sprechtag, Adresse und Kind eine Nachricht.
   * Eine leere Id-Liste oder durchweg unbekannte Ids führen zu keinem Sende-Aufruf und zu keinem
   * Fehler. Der Versand ist best-effort: Scheitert der Sender, wird der Fehler protokolliert, als
   * {@link ZustellungResult#FEHLGESCHLAGEN} gemeldet und mit den übrigen Gruppen fortgefahren; fehlt
   * der Sprechtag inzwischen, entsteht für die Gruppe gar keine Nachricht.
   *
   * @return je verschickter oder gescheiterter Nachricht die Buchungen, die sie trug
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

    // Je Sprechtag genau einmal geladen: Ein Lauf erinnert typischerweise viele Familien
    // desselben Sprechtags, und der Kopf ändert sich nicht zwischen zwei Gruppen.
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
      log.warn("Erinnerung an {} übersprungen: Sprechtag nicht mehr gefunden", empfaenger.elternEmail());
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
      log.warn("Erinnerung an {} fehlgeschlagen: {}", empfaenger.elternEmail(), e.getMessage());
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
   * Setzt den Fließtext aus den i18n-Bausteinen zusammen — Spiegelbild von
   * {@code BuchungsbestaetigungService.buildText}, ohne Notiz: Die Erinnerung fasst nur zusammen,
   * was bereits bestätigt ist.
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
      header.add(i18n.getTranslation("erinnerung.mail.location", LOCALE, sprechtag.location().trim()));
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
              "erinnerung.mail.termin", LOCALE, Formats.time(termin.time()), termin.lehrkraft(), termin.fach()));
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
