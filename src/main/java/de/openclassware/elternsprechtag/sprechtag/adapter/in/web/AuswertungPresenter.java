package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.AngabenEntfernen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.BuchungRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.LehrkraftPlan;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.NotReached;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewAuswertung.SprechtagAuswertung;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.PrintTagesplan;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.PrintTagesplan.PrintedFile;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.Result;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.Offer;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Stornieren;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Umbuchen;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Umbuchen.SlotOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.Umbuchen.UmbuchenRequest;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.SprechtagMessages.Message;
import de.openclassware.elternsprechtag.sprechtag.domain.MailType;
import de.openclassware.elternsprechtag.sprechtag.domain.SprechtagStatus;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@RequiredArgsConstructor
@Component
class AuswertungPresenter {

  private final ViewAuswertung viewAuswertung;
  private final Stornieren stornieren;
  private final Umbuchen umbuchen;
  private final RecordAusfall recordAusfall;
  private final AngabenEntfernen angabenEntfernen;
  private final PrintTagesplan printTagesplan;

  Optional<SprechtagAuswertung> viewAuswertung(UUID sprechtagId) {
    return viewAuswertung.viewAuswertung(sprechtagId);
  }

  /**
   * Ob die Ansicht je Zeile eine Storno-Aktion anbietet. Nur an einem veröffentlichten Sprechtag:
   * Danach ist „wieder frei" eine Lüge, weil niemand mehr bucht, und ein Löschverlangen nach dem
   * Sprechtag ist Anonymisierung, nicht Storno.
   *
   * <p>Die Entscheidung liegt hier und nicht im View — der rendert nur, was er bekommt. Verbindlich
   * ist sie ohnehin erst im Use Case: Die Route ist per URL für jeden Status erreichbar.
   */
  boolean canStornieren(SprechtagAuswertung auswertung) {
    return auswertung.status() == SprechtagStatus.VEROEFFENTLICHT;
  }

  /**
   * Ob die Ansicht den Einstieg ins Nachtragen anbietet. Dieselbe Bedingung wie beim Storno: Nur an
   * einem veröffentlichten Sprechtag gibt es Termine, die eine Familie belegen könnte.
   *
   * <p>Verbindlich ist auch das erst im {@code Nachtragen}-Use-Case — die Route ist per URL für
   * jeden Status erreichbar.
   */
  boolean canNachtragen(SprechtagAuswertung auswertung) {
    return auswertung.status() == SprechtagStatus.VEROEFFENTLICHT;
  }

  /**
   * Ob die Ansicht die Sammelaktion „Lehrkraft fällt aus" anbietet. Dieselbe Bedingung wie beim
   * Storno und aus demselben Grund: Verbindlich ist sie ohnehin erst im
   * {@code RecordAusfall}-Use-Case — die Route ist per URL für jeden Status erreichbar.
   */
  boolean canRecordAusfall(SprechtagAuswertung auswertung) {
    return auswertung.status() == SprechtagStatus.VEROEFFENTLICHT;
  }

  /**
   * Ob die Ansicht den Hinweis auf die abgelaufene Aufbewahrungsfrist zeigt, und mit welchem Datum
   * (Issue #127). Ohne ihn hielte der Organizer die Pseudonyme und leeren Notizen für einen Fehler.
   *
   * <p>Unabhängig vom Status: Auch die Buchungen eines abgesagten Sprechtags werden anonymisiert.
   * Solange die Frist läuft — oder ein abgebrochener Lauf den Sprechtag noch nicht vermerkt hat —
   * bleibt das Optional leer.
   */
  Optional<LocalDate> anonymisierungNotice(SprechtagAuswertung auswertung) {
    return Optional.ofNullable(auswertung.anonymisiertAm());
  }

  /**
   * Die Arbeitsliste „Nicht erreicht" (Issue #110). Leer heißt: kein Block — auch dann nicht, wenn
   * der Sprechtag schon anonymisiert ist; anonymisierte Buchungen führt die Liste ohnehin nicht.
   */
  List<NotReached> notReached(SprechtagAuswertung auswertung) {
    return auswertung.notReached();
  }

  /** Der i18n-Schlüssel, unter dem die Liste eine Nachrichtenart nennt. */
  String messageKey(MailType type) {
    return switch (type) {
      case BESTAETIGUNG -> "auswertung.not-reached.type.buchungsbestaetigung";
      case ERINNERUNG -> "auswertung.not-reached.type.erinnerung";
      case ABSAGE -> "auswertung.not-reached.type.absage";
      case AUSFALL -> "auswertung.not-reached.type.ausfall";
    };
  }

  /**
   * Ob die Tabelle eine Aktionsspalte trägt: überall dort, wo es an irgendeiner Zeile etwas zu tun
   * geben kann — Storno und Umbuchen am veröffentlichten Sprechtag, „Angaben entfernen" auch danach.
   * Nach dem Anonymisierungs-Lauf gibt es nichts mehr zu entfernen, die Spalte fällt weg.
   */
  boolean hasActionColumn(SprechtagAuswertung auswertung) {
    return auswertung.status() != SprechtagStatus.ENTWURF && auswertung.anonymisiertAm() == null;
  }

  /**
   * Ob diese Zeile „Angaben entfernen" anbietet (Issue #129): solange ihre Angaben noch dastehen,
   * und an einem veröffentlichten Sprechtag nur für eine stornierte Buchung — eine geltende Zusage
   * läuft dort über das Storno mit entfernten Angaben. Verbindlich prüft der Termin.
   */
  boolean canAngabenEntfernen(SprechtagAuswertung auswertung, BuchungRow row) {
    return hasActionColumn(auswertung)
        && row.anonymisiertAm() == null
        && (row.storniert() || auswertung.status() != SprechtagStatus.VEROEFFENTLICHT);
  }

  /** Ob diese Zeile Storno und Umbuchen anbietet — nur eine geltende Zusage, nur veröffentlicht. */
  boolean canStornieren(SprechtagAuswertung auswertung, BuchungRow row) {
    return canStornieren(auswertung) && !row.storniert();
  }

  /**
   * Der Vermerk „Angaben entfernt am …" an der Zeile. Nach dem Anonymisierungs-Lauf erklärt der
   * Hinweis über der Tabelle alles, der Vermerk an jeder Zeile wäre nur Wiederholung.
   */
  Optional<LocalDate> angabenEntferntNote(SprechtagAuswertung auswertung, BuchungRow row) {
    if (auswertung.anonymisiertAm() != null) {
      return Optional.empty();
    }
    return Optional.ofNullable(row.anonymisiertAm());
  }

  /**
   * Das Etikett unter der Uhrzeit einer stornierten Zeile: „entfallen", wenn der Ausfall der
   * Lehrkraft sie zurückgenommen hat, sonst „storniert". Eine geltende Zusage trägt keins.
   */
  Optional<String> stateLabelKey(BuchungRow row) {
    if (!row.storniert()) {
      return Optional.empty();
    }
    return Optional.of(
        row.entfallen() ? "auswertung.row.entfallen" : "auswertung.row.storniert");
  }

  /** Ob es den Schalter „Stornierte anzeigen" braucht — nur, wenn es Stornierte gibt. */
  boolean hasStornierte(SprechtagAuswertung auswertung) {
    return auswertung.plans().stream().anyMatch(plan -> !plan.stornierte().isEmpty());
  }

  /**
   * Die Zeilen eines Plans, wie der View sie zeigt: die geltenden Zusagen, auf Wunsch mit den
   * stornierten dazwischen — chronologisch, eine stornierte vor einer späteren Buchung desselben
   * Slots.
   */
  List<BuchungRow> visibleRows(LehrkraftPlan plan, boolean stornierteVisible) {
    if (!stornierteVisible || plan.stornierte().isEmpty()) {
      return plan.rows();
    }
    List<BuchungRow> all = new ArrayList<>(plan.stornierte());
    all.addAll(plan.rows());
    // Stabil sortiert: Bei gleicher Startzeit bleibt die stornierte vor der geltenden stehen.
    all.sort(Comparator.comparing(BuchungRow::startTime));
    return all;
  }

  /**
   * Reicht das Storno an den Use Case durch.
   *
   * @param angabenEntfernen ob die Angaben der Familie im selben Zug fallen — das Löschverlangen
   *     vor dem Sprechtag
   * @return leer, wenn es geklappt hat — sonst die Begründung der Weigerung. Eine verletzte
   *     Vorbedingung (fremder Tab, Sprechtag inzwischen abgeschlossen) soll der Organizer sehen und
   *     nicht als stille Wirkungslosigkeit erleben.
   */
  Optional<Message> stornieren(UUID buchungId, boolean angabenEntfernen) {
    try {
      stornieren.stornieren(buchungId, angabenEntfernen);
      return Optional.empty();
    } catch (RuntimeException error) {
      return Optional.of(SprechtagMessages.messageFor(error));
    }
  }

  /** Der i18n-Schlüssel der Erfolgsmeldung — mit entfernten Angaben sagt sie das dazu. */
  String stornoSuccessKey(boolean angabenEntfernen) {
    return angabenEntfernen
        ? "auswertung.storno.success-angaben-entfernt"
        : "auswertung.storno.success";
  }

  /**
   * Reicht „Angaben entfernen" an den Use Case durch — Spiegelbild zu
   * {@link #stornieren(UUID, boolean)}.
   *
   * @return leer, wenn es geklappt hat — sonst die Begründung der Weigerung.
   */
  Optional<Message> angabenEntfernen(UUID buchungId) {
    try {
      angabenEntfernen.angabenEntfernen(buchungId);
      return Optional.empty();
    } catch (RuntimeException error) {
      return Optional.of(SprechtagMessages.messageFor(error));
    }
  }

  /**
   * Die freien Slots derselben Lehrkraft wie die übergebene Buchung — das Angebot des
   * Umbuchen-Dialogs. Reicht nur durch: Die Auswahl trifft {@code Umbuchen} selbst.
   */
  List<SlotOption> buchbareSlots(UUID buchungId) {
    return umbuchen.buchbareSlots(buchungId);
  }

  /**
   * Reicht das Umbuchen an den Use Case durch — Spiegelbild zu {@link #stornieren(UUID)}.
   *
   * @return leer, wenn es geklappt hat — sonst die Begründung der Weigerung.
   */
  Optional<Message> umbuchen(UUID buchungId, UUID newTerminId) {
    try {
      umbuchen.umbuchen(new UmbuchenRequest(buchungId, newTerminId));
      return Optional.empty();
    } catch (RuntimeException error) {
      return Optional.of(SprechtagMessages.messageFor(error));
    }
  }

  /**
   * Die Slots dieser Lehrkraft an diesem Sprechtag und ob die Familien danach selbst neu buchen
   * können — das Angebot des Ausfall-Dialogs. Reicht nur durch: Die Auswahl trifft der Dialog,
   * verbindlich entschieden wird in {@link #recordAusfall(List)}.
   */
  Offer ausfallOffer(UUID sprechtagId, UUID lehrkraftId) {
    return recordAusfall.offer(sprechtagId, lehrkraftId);
  }

  /**
   * Reicht die Sammelaktion an den Use Case durch.
   *
   * @return das Ergebnis, wenn es geklappt hat — sonst die Begründung der Weigerung
   */
  AusfallOutcome recordAusfall(List<UUID> terminIds) {
    try {
      return AusfallOutcome.success(recordAusfall.recordAusfall(terminIds));
    } catch (RuntimeException error) {
      return AusfallOutcome.refusal(SprechtagMessages.messageFor(error));
    }
  }

  /** Ergebnis der Sammelaktion — entweder das echte Ergebnis oder die Begründung der Weigerung. */
  record AusfallOutcome(Result result, Message refusal) {
    static AusfallOutcome success(Result result) {
      return new AusfallOutcome(result, null);
    }

    static AusfallOutcome refusal(Message refusal) {
      return new AusfallOutcome(null, refusal);
    }

    boolean isRefusal() {
      return refusal != null;
    }
  }

  /**
   * Was die View unter der Filterzeile zeigt: Lehrkraft-Filter und Namenssuche gelten zugleich
   * (Issue #121). {@code lehrkraftId == null} bedeutet „alle Lehrkräfte", ein leerer Suchbegriff „keine
   * Suche". Reine Ableitung ohne Zustand — Auswahl und Begriff hält der View.
   */
  PlanDisplay display(
      List<LehrkraftPlan> all, UUID lehrkraftId, String searchTerm, boolean stornierteVisible) {
    List<LehrkraftPlan> plans =
        lehrkraftId == null
            ? all
            : all.stream().filter(plan -> plan.lehrkraftId().equals(lehrkraftId)).toList();
    NameSearch search = NameSearch.of(searchTerm);
    List<LehrkraftPlan> matches = search.filter(plans, stornierteVisible);
    Optional<String> noMatch =
        search.isActive() && matches.isEmpty() ? Optional.of(search.term()) : Optional.empty();
    // Ausgeblendete stornierte Treffer verschwiegen sonst eine gespeicherte Buchung der Familie —
    // beim Auskunftsverlangen genau die falsche Antwort.
    int hiddenStornierte = stornierteVisible ? 0 : search.stornierteMatches(plans);
    return new PlanDisplay(matches, noMatch, hiddenStornierte);
  }

  /**
   * Die Pläne, die die View rendert; dazu der Suchbegriff für „Keine Buchung passt zu …", wenn eine
   * Suche nichts findet, und die Zahl passender stornierter Buchungen, die der Schalter gerade
   * ausblendet ({@code 0}: kein Hinweis).
   */
  record PlanDisplay(
      List<LehrkraftPlan> plans, Optional<String> noMatchFor, int hiddenStornierte) {}

  /**
   * Ob die Ansicht den Download der Tagespläne anbietet (Issue #120): sobald der Sprechtag eine
   * beteiligte Lehrkraft hat, in jedem Status. Filter und Suche spielen keine Rolle — gedruckt wird
   * immer der vollständige Tag jeder Lehrkraft.
   */
  boolean canPrint(SprechtagAuswertung auswertung) {
    return !auswertung.plans().isEmpty();
  }

  /** Reicht den Druck an den Use Case durch — er lädt selbst, frisch aus der Datenbank. */
  Optional<PrintedFile> print(UUID sprechtagId) {
    return printTagesplan.printTagesplaene(sprechtagId);
  }
}
