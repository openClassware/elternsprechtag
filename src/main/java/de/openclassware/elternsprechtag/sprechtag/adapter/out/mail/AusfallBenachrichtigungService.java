package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import com.vaadin.flow.i18n.I18NProvider;
import de.openclassware.elternsprechtag.config.ElternsprechtagProperties;
import de.openclassware.elternsprechtag.sprechtag.adapter.Elternlink;
import de.openclassware.elternsprechtag.sprechtag.adapter.Formats;
import de.openclassware.elternsprechtag.sprechtag.adapter.out.mail.BenachrichtigungSender.Nachricht;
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
 * als fertige {@link Nachricht} an den {@link BenachrichtigungSender}-Port — Spiegelbild von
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

  private final BuchungQueries buchungsAnsichten;
  private final SprechtagQueries sprechtagAnsichten;
  private final BenachrichtigungSender sender;
  private final I18NProvider i18n;
  private final ElternsprechtagProperties properties;
  private final Elternlink elternlink;

  /** Ein entfallener Termin dieses Kindes an diesem Sprechtag. */
  private record AusfallPosition(LocalTime zeit, String lehrkraft, String fach) {}

  /**
   * Benachrichtigt die Familien genau dieser stornierten Buchungen — je Sprechtag, Adresse und Kind
   * eine Nachricht. Eine leere Id-Liste oder durchweg unbekannte Ids führen zu keinem Sende-Aufruf und
   * zu keinem Fehler. Best-effort: Scheitert der Sender, wird der Fehler protokolliert, als
   * {@link ZustellungResult#FEHLGESCHLAGEN} gemeldet und mit den übrigen Gruppen fortgefahren; fehlt
   * der Sprechtag inzwischen, entsteht für die Gruppe gar keine Nachricht.
   *
   * @return je verschickter oder gescheiterter Nachricht die Buchungen, die sie trug
   */
  public List<Dispatch> benachrichtige(List<BuchungId> buchungIds, boolean nachbuchbar) {
    if (buchungIds == null || buchungIds.isEmpty()) {
      return List.of();
    }
    List<ReceiptRow> zeilen = buchungsAnsichten.receipts(buchungIds);
    if (zeilen.isEmpty()) {
      return List.of();
    }

    Map<Empfaenger, List<ReceiptRow>> gruppen = Empfaenger.gruppiere(zeilen);

    // Je Sprechtag genau einmal geladen: Eine Sammelaktion betrifft typischerweise viele Familien
    // desselben Sprechtags, und der Kopf ändert sich nicht zwischen zwei Gruppen.
    Map<UUID, Optional<SprechtagQueries.Header>> koepfe = new LinkedHashMap<>();
    List<Dispatch> versand = new ArrayList<>();
    for (Map.Entry<Empfaenger, List<ReceiptRow>> gruppe : gruppen.entrySet()) {
      Optional<SprechtagQueries.Header> kopf =
          koepfe.computeIfAbsent(
              gruppe.getKey().sprechtagId(),
              id -> sprechtagAnsichten.header(SprechtagId.of(id)));
      sendeAn(gruppe.getKey(), gruppe.getValue(), kopf, nachbuchbar).ifPresent(versand::add);
    }
    return versand;
  }

  private Optional<Dispatch> sendeAn(
      Empfaenger empfaenger,
      List<ReceiptRow> zeilen,
      Optional<SprechtagQueries.Header> kopf,
      boolean nachbuchbar) {
    if (kopf.isEmpty()) {
      log.warn(
          "Ausfall-Benachrichtigung an {} übersprungen: Sprechtag nicht mehr gefunden",
          empfaenger.elternEmail());
      return Optional.empty();
    }
    List<BuchungId> buchungen = zeilen.stream().map(ReceiptRow::buchung).toList();
    try {
      String datum = Formats.dateLong(kopf.get().date());
      String betreff =
          i18n.getTranslation("ausfall.mail.subject", LOCALE, kopf.get().title(), datum);
      String text = baueText(kopf.get(), datum, empfaenger, positionen(zeilen), nachbuchbar);
      sender.sende(new Nachricht(empfaenger.elternEmail(), betreff, text));
      return Optional.of(new Dispatch(buchungen, ZustellungResult.ABGESCHICKT));
    } catch (RuntimeException e) {
      log.warn("Ausfall-Benachrichtigung an {} fehlgeschlagen: {}", empfaenger.elternEmail(), e.getMessage());
      return Optional.of(new Dispatch(buchungen, ZustellungResult.FEHLGESCHLAGEN));
    }
  }

  private List<AusfallPosition> positionen(List<ReceiptRow> zeilen) {
    List<AusfallPosition> positionen = new ArrayList<>();
    for (ReceiptRow zeile : zeilen) {
      positionen.add(new AusfallPosition(zeile.time(), zeile.lehrkraftName(), zeile.fach()));
    }
    return positionen;
  }

  /**
   * Setzt den Fließtext aus den i18n-Bausteinen zusammen — Spiegelbild von
   * {@code ErinnerungBenachrichtigungService.baueText}, ohne Ort und ohne Notiz. Nimmt der
   * Sprechtag noch Elternbuchungen an, führt ein eigener Absatz mit dem Elternlink zurück in die
   * Buchung (Issue #109) — der Link allein auf einer Zeile, damit jedes Mailprogramm ihn klickbar
   * macht. Sonst verweist die Mail wie bisher nur an die Schule; der Schulkontakt steht in beiden
   * Fällen.
   */
  private String baueText(
      SprechtagQueries.Header sprechtag,
      String datum,
      Empfaenger empfaenger,
      List<AusfallPosition> termine,
      boolean nachbuchbar) {
    List<String> absaetze = new ArrayList<>();
    absaetze.add(i18n.getTranslation("ausfall.mail.greeting", LOCALE));
    absaetze.add(i18n.getTranslation("ausfall.mail.intro", LOCALE, sprechtag.title(), datum));
    absaetze.add(
        i18n.getTranslation(
            "ausfall.mail.schueler", LOCALE, empfaenger.schuelerName(), empfaenger.klasse()));

    List<String> liste = new ArrayList<>();
    liste.add(i18n.getTranslation("ausfall.mail.termine", LOCALE));
    for (AusfallPosition termin : termine) {
      liste.add(
          i18n.getTranslation(
              "ausfall.mail.termin", LOCALE, Formats.time(termin.zeit()), termin.lehrkraft(), termin.fach()));
    }
    absaetze.add(String.join("\n", liste));

    if (nachbuchbar) {
      absaetze.add(
          i18n.getTranslation(
              "ausfall.mail.nachbuchen", LOCALE, elternlink.zu(sprechtag.accessToken())));
    }

    absaetze.add(
        i18n.getTranslation("ausfall.mail.schulkontakt", LOCALE, sprechtag.schulkontakt().trim()));
    absaetze.add(i18n.getTranslation("ausfall.mail.closing", LOCALE, properties.getSchoolname()));
    return String.join("\n\n", absaetze);
  }
}
