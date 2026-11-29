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
   * Whether the view offers a Storno action per row. Only at a veröffentlichter Sprechtag:
   * afterwards "buchbar again" is a lie, because nobody makes a Buchung any more, and a demand for
   * deletion after the Sprechtag is Anonymisierung, not Storno.
   *
   * <p>The decision lies here and not in the view — that one only renders what it gets. It is
   * binding only in the use case anyway: the route is reachable by URL for every status.
   */
  boolean canStornieren(SprechtagAuswertung auswertung) {
    return auswertung.status() == SprechtagStatus.VEROEFFENTLICHT;
  }

  /**
   * Whether the view offers the entry into the Nachtragen. The same condition as for the Storno:
   * only at a veröffentlichter Sprechtag are there Termine a Familie could take.
   *
   * <p>This, too, is binding only in the {@code Nachtragen} use case — the route is reachable by
   * URL for every status.
   */
  boolean canNachtragen(SprechtagAuswertung auswertung) {
    return auswertung.status() == SprechtagStatus.VEROEFFENTLICHT;
  }

  /**
   * Whether the view offers the bulk action "Lehrkraft fällt aus". The same condition as for the
   * Storno and for the same reason: it is binding only in the {@code RecordAusfall} use case anyway
   * — the route is reachable by URL for every status.
   */
  boolean canRecordAusfall(SprechtagAuswertung auswertung) {
    return auswertung.status() == SprechtagStatus.VEROEFFENTLICHT;
  }

  /**
   * Whether the view shows the notice on the expired Aufbewahrungsfrist, and with which date (Issue
   * #127). Without it the Organizer would take the Pseudonyme and empty Notizen for a defect.
   *
   * <p>Independent of the status: the Buchungen of an abgesagter Sprechtag are anonymisiert, too.
   * As long as the Aufbewahrungsfrist is running — or an aborted run has not recorded the Sprechtag
   * yet — the Optional stays empty.
   */
  Optional<LocalDate> anonymisierungNotice(SprechtagAuswertung auswertung) {
    return Optional.ofNullable(auswertung.anonymisiertAm());
  }

  /**
   * The work list "Nicht erreicht" (Issue #110). Empty means: no block — not even when the
   * Sprechtag is already anonymisiert; the list does not carry anonymisierte Buchungen anyway.
   */
  List<NotReached> notReached(SprechtagAuswertung auswertung) {
    return auswertung.notReached();
  }

  /** The i18n key under which the list names a mail type. */
  String messageKey(MailType type) {
    return switch (type) {
      case BESTAETIGUNG -> "auswertung.not-reached.type.buchungsbestaetigung";
      case ERINNERUNG -> "auswertung.not-reached.type.erinnerung";
      case ABSAGE -> "auswertung.not-reached.type.absage";
      case AUSFALL -> "auswertung.not-reached.type.ausfall";
    };
  }

  /**
   * Whether the table carries an action column: wherever there can be something to do at any row —
   * Storno and Umbuchen at a veröffentlichter Sprechtag, "Angaben entfernen" also afterwards. After
   * the Anonymisierung run there is nothing left to remove, the column goes away.
   */
  boolean hasActionColumn(SprechtagAuswertung auswertung) {
    return auswertung.status() != SprechtagStatus.ENTWURF && auswertung.anonymisiertAm() == null;
  }

  /**
   * Whether this row offers "Angaben entfernen" (Issue #129): as long as its Angaben are still
   * there, and at a veröffentlichter Sprechtag only for a stornierte Buchung — a valid Zusage goes
   * there through the Storno with entfernte Angaben. The binding check is made by the Termin.
   */
  boolean canAngabenEntfernen(SprechtagAuswertung auswertung, BuchungRow row) {
    return hasActionColumn(auswertung)
        && row.anonymisiertAm() == null
        && (row.storniert() || auswertung.status() != SprechtagStatus.VEROEFFENTLICHT);
  }

  /** Whether this row offers Storno and Umbuchen — only a valid Zusage, only veröffentlicht. */
  boolean canStornieren(SprechtagAuswertung auswertung, BuchungRow row) {
    return canStornieren(auswertung) && !row.storniert();
  }

  /**
   * The remark "Angaben entfernt am …" at the row. After the Anonymisierung run the notice above
   * the table explains everything, the remark at every row would only be repetition.
   */
  Optional<LocalDate> angabenEntferntNote(SprechtagAuswertung auswertung, BuchungRow row) {
    if (auswertung.anonymisiertAm() != null) {
      return Optional.empty();
    }
    return Optional.ofNullable(row.anonymisiertAm());
  }

  /**
   * The label below the time of a stornierte row: "entfallen" if the Ausfall of the Lehrkraft has
   * taken it back, otherwise "storniert". A valid Zusage carries none.
   */
  Optional<String> stateLabelKey(BuchungRow row) {
    if (!row.storniert()) {
      return Optional.empty();
    }
    return Optional.of(
        row.entfallen() ? "auswertung.row.entfallen" : "auswertung.row.storniert");
  }

  /** Whether the toggle "Stornierte anzeigen" is needed — only if there are stornierte ones. */
  boolean hasStornierte(SprechtagAuswertung auswertung) {
    return auswertung.plans().stream().anyMatch(plan -> !plan.stornierte().isEmpty());
  }

  /**
   * The rows of a plan as the view shows them: the valid Zusagen, on demand with the stornierte
   * ones in between — chronological, a stornierte one before a later Buchung of the same Slot.
   */
  List<BuchungRow> visibleRows(LehrkraftPlan plan, boolean stornierteVisible) {
    if (!stornierteVisible || plan.stornierte().isEmpty()) {
      return plan.rows();
    }
    List<BuchungRow> all = new ArrayList<>(plan.stornierte());
    all.addAll(plan.rows());
    // Sorted stably: at the same start time the stornierte one stays before the valid one.
    all.sort(Comparator.comparing(BuchungRow::startTime));
    return all;
  }

  /**
   * Passes the Storno on to the use case.
   *
   * @param angabenEntfernen whether the Angaben of the Familie fall in the same go — the demand for
   *     deletion before the Sprechtag
   * @return empty if it worked — otherwise the reason for the refusal. A violated precondition
   *     (other tab, Sprechtag meanwhile abgeschlossen) is something the Organizer should see and
   *     not experience as silent ineffectiveness.
   */
  Optional<Message> stornieren(UUID buchungId, boolean angabenEntfernen) {
    try {
      stornieren.stornieren(buchungId, angabenEntfernen);
      return Optional.empty();
    } catch (RuntimeException error) {
      return Optional.of(SprechtagMessages.messageFor(error));
    }
  }

  /** The i18n key of the success message — with entfernte Angaben it says so. */
  String stornoSuccessKey(boolean angabenEntfernen) {
    return angabenEntfernen
        ? "auswertung.storno.success-angaben-entfernt"
        : "auswertung.storno.success";
  }

  /**
   * Passes "Angaben entfernen" on to the use case — mirror image of {@link #stornieren(UUID,
   * boolean)}.
   *
   * @return empty if it worked — otherwise the reason for the refusal.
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
   * The buchbare Slots of the same Lehrkraft as the given Buchung — the offer of the Umbuchen
   * dialog. Only passes on: the selection is made by {@code Umbuchen} itself.
   */
  List<SlotOption> buchbareSlots(UUID buchungId) {
    return umbuchen.buchbareSlots(buchungId);
  }

  /**
   * Passes the Umbuchen on to the use case — mirror image of {@link #stornieren(UUID, boolean)}.
   *
   * @return empty if it worked — otherwise the reason for the refusal.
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
   * The Slots of this Lehrkraft at this Sprechtag and whether the Familien can make a new Buchung
   * themselves afterwards — the offer of the Ausfall dialog. Only passes on: the selection is made
   * by the dialog, the binding decision is made in {@link #recordAusfall(List)}.
   */
  Offer ausfallOffer(UUID sprechtagId, UUID lehrkraftId) {
    return recordAusfall.offer(sprechtagId, lehrkraftId);
  }

  /**
   * Passes the bulk action on to the use case.
   *
   * @return the result if it worked — otherwise the reason for the refusal
   */
  AusfallOutcome recordAusfall(List<UUID> terminIds) {
    try {
      return AusfallOutcome.success(recordAusfall.recordAusfall(terminIds));
    } catch (RuntimeException error) {
      return AusfallOutcome.refusal(SprechtagMessages.messageFor(error));
    }
  }

  /** Outcome of the bulk action — either the real result or the reason for the refusal. */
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
   * What the view shows below the filter row: Lehrkraft filter and name search apply at the same
   * time (Issue #121). {@code lehrkraftId == null} means "all Lehrkräfte", an empty search term "no
   * search". Pure derivation without state — selection and term are held by the view.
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
    // Hidden stornierte matches would otherwise conceal a stored Buchung of the Familie — at a
    // demand for information exactly the wrong answer.
    int hiddenStornierte = stornierteVisible ? 0 : search.stornierteMatches(plans);
    return new PlanDisplay(matches, noMatch, hiddenStornierte);
  }

  /**
   * The plans the view renders; in addition the search term for "Keine Buchung passt zu …" if a
   * search finds nothing, and the number of matching stornierte Buchungen the toggle is hiding
   * right now ({@code 0}: no notice).
   */
  record PlanDisplay(
      List<LehrkraftPlan> plans, Optional<String> noMatchFor, int hiddenStornierte) {}

  /**
   * Whether the view offers the download of the Tagespläne (Issue #120): as soon as the Sprechtag
   * has a participating Lehrkraft, in every status. Filter and search play no part — what is
   * printed is always the complete day of every Lehrkraft.
   */
  boolean canPrint(SprechtagAuswertung auswertung) {
    return !auswertung.plans().isEmpty();
  }

  /** Passes the printing on to the use case — it loads by itself, fresh from the database. */
  Optional<PrintedFile> print(UUID sprechtagId) {
    return printTagesplan.printTagesplaene(sprechtagId);
  }
}
