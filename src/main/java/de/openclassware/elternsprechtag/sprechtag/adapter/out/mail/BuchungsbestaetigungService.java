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
 * Formuliert nach einem Buchungsvorgang die Bestätigungsmail und übergibt sie als fertige
 * {@link Message} an den {@link BenachrichtigungSender}-Port — Spiegelbild zu
 * {@link AbsageBenachrichtigungService}. Die Mail ist ein reiner Beleg: Sie enthält keinerlei
 * Aktion, insbesondere keinen Storno-Link. Die Kernmethode ist synchron und ohne echtes SMTP
 * verifizierbar; ausgelöst wird sie über {@link MailBenachrichtigungen}.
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
   * Ein bestätigter Termin des Vorgangs: wann, bei wem, in welchem Fach — und die Notiz, die genau
   * dieser Lehrkraft gilt. {@code notiz} darf {@code null} sein, dann entfällt die Notiz-Zeile.
   */
  record TerminPosition(LocalTime time, String lehrkraft, String fach, String notiz) {}

  /**
   * Der komplette Beleg eines Absendevorgangs. Empfänger und Kopfdaten sind aus den geladenen
   * Buchungen abgeleitet, nicht aus der Anfrage übernommen. {@code ort} darf {@code null} sein —
   * dann entfällt der Ort-Abschnitt; {@code schulkontakt} ist am Sprechtag Pflicht.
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
   * Bestätigt genau die Buchungen dieses Absendevorgangs mit <b>einer</b> Nachricht an die dort
   * hinterlegte Adresse. Eine leere Id-Liste oder durchweg unbekannte Ids führen zu keinem
   * Sende-Aufruf und zu keinem Fehler. Der Versand ist best-effort: scheitert der Sender, wird der
   * Fehler per {@code log.warn} protokolliert und als {@link ZustellungResult#FEHLGESCHLAGEN}
   * gemeldet — die Buchung bleibt gültig, es gibt kein Retry. Ist der Sprechtag inzwischen
   * verschwunden, entsteht gar keine Nachricht.
   * Betreff und Text stammen aus {@code vaadin-i18n/translations.properties} (direkt über den
   * {@link I18NProvider}, weil der Versand ohne Vaadin-{@code UI}-Kontext läuft), Datum und Uhrzeit
   * aus {@link Formats}.
   *
   * <p>Bewusst <b>ohne</b> eigenes {@code @Transactional}: Die beiden Abfragen sind je für sich
   * abgeschlossen. So hält der Versand keine DB-Verbindung — ein hängender SMTP-Server (JavaMail
   * wartet voreingestellt unbegrenzt) könnte sonst je Buchung eine Verbindung des Pools blockieren
   * und den Pool erschöpfen, während der Versand hier bei <em>jeder</em> Buchung läuft.
   *
   * <p>Dass die Ids nach dem Commit überhaupt noch gelten, liegt daran, dass die Domäne sie selbst
   * vergibt und ein erneutes Speichern des Termin-Aggregats sie nicht verändert (ADR 0004).
   *
   * @param anlass wählt den Einstiegsbaustein — ein Umbuchen listet nur den einen geänderten
   *     Termin, nicht den vollständigen Vorgang, und der Standardtext würde hier in die Irre führen
   * @return die eine Nachricht samt den Buchungen, die sie trug — oder nichts, wenn keine entstand
   */
  public List<Dispatch> send(List<BuchungId> buchungIds, Reason reason) {
    if (buchungIds == null || buchungIds.isEmpty()) {
      return List.of();
    }
    // Die Query sortiert bereits nach Startzeit; die Mail listet damit chronologisch.
    List<ReceiptRow> rows = buchungQueries.receipts(buchungIds);
    if (rows.isEmpty()) {
      // Unbekannte Ids (etwa nach zwischenzeitlicher Löschung): nichts zu bestätigen, kein Fehler.
      return List.of();
    }
    ReceiptRow first = rows.get(0);
    Optional<SprechtagQueries.Header> header =
        sprechtagQueries.header(SprechtagId.of(first.sprechtagId()));
    if (header.isEmpty()) {
      log.warn(
          "Buchungsbestätigung an {} übersprungen: Sprechtag nicht mehr gefunden",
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
      sender.send(new Message(buchungsbestaetigung.empfaenger(), subject, buildText(buchungsbestaetigung, reason)));
      return List.of(new Dispatch(buchungen, ZustellungResult.ABGESCHICKT));
    } catch (RuntimeException e) {
      // Best-effort: Weder ein Zustellproblem noch ein Fehler beim Formulieren (fehlender
      // Textbaustein) darf die festgeschriebene Buchung entwerten oder als unbehandelte Ausnahme
      // aus dem @Async-Thread entkommen. Die Familie hat die Bestätigung aber nicht bekommen.
      log.warn("Buchungsbestätigung an {} fehlgeschlagen: {}", first.elternEmail(), e.getMessage());
      return List.of(new Dispatch(buchungen, ZustellungResult.FEHLGESCHLAGEN));
    }
  }

  /**
   * Fügt Beleg-Zeilen und Sprechtag-Kopf zum Record zusammen. Alle Buchungen eines Vorgangs teilen
   * Adresse, Kind und Sprechtag; abgeleitet werden sie aus der ersten Zeile. Der Kopf kommt aus
   * einem zweiten Port — kein Join über die Grenze der Aggregate.
   */
  private Buchungsbestaetigung toBuchungsbestaetigung(List<ReceiptRow> rows, SprechtagQueries.Header header) {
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
   * Setzt den Fließtext aus den i18n-Bausteinen zusammen. Die Terminliste ist beliebig lang, daher
   * ist der Text nicht ein einzelner Format-String wie bei der Absage. Der Ort-Abschnitt entfällt
   * vollständig, wenn nichts hinterlegt ist — keine leere Zeile, keine leere Überschrift; der
   * Schulkontakt ist Pflicht und daher immer dabei. Die Notiz steht eingerückt unter ihrer
   * Terminzeile; ein Termin ohne Notiz bleibt einzeilig.
   */
  private String buildText(Buchungsbestaetigung b, Reason reason) {
    List<String> paragraphs = new ArrayList<>();
    paragraphs.add(i18n.getTranslation("buchung.mail.greeting", LOCALE));
    // Ein Umbuchen trägt nur den einen geänderten Termin, nicht den vollständigen Vorgang — der
    // Standardtext würde eine Familie mit mehreren Terminen glauben lassen, die anderen seien weg.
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
    // Eigener Absatz mit eigener Beschriftung — der Schulkontakt ist mehrzeiliger Freitext und
    // passt in keinen laufenden Satz. Er ist ab dem Entwurf Pflicht, kann hier also nicht fehlen.
    paragraphs.add(i18n.getTranslation("buchung.mail.schulkontakt", LOCALE, b.schulkontakt().trim()));
    paragraphs.add(i18n.getTranslation("buchung.mail.closing", LOCALE, properties.getSchoolname()));
    return String.join("\n\n", paragraphs);
  }

  private static boolean hasContent(String value) {
    return value != null && !value.isBlank();
  }
}
