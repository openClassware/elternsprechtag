package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.List;

/**
 * Vorgangs-Ereignis einer Ausfall-Sammelaktion (Issue #156): die Buchungen, die dabei mit-storniert
 * wurden — über beliebig viele Termine derselben Lehrkraft hinweg.
 *
 * <p>Nicht von einem Aggregat gemeldet, sondern vom {@code RecordAusfall}-Use-Case aus den
 * einzelnen {@code Termin.markEntfallen}-Aufrufen gebündelt — wie {@link ErinnerungDue} bei
 * einem Scheduler-Lauf, nur über eine Organizer-Sammelaktion statt über einen Zeittrigger.
 *
 * <p>{@code nachbuchbar} hält fest, ob der Sprechtag zum Zeitpunkt des Ausfalls noch Elternbuchungen
 * annahm ({@link Sprechtag#acceptsElternBuchungen}). Nur dann führt die Nachricht über den
 * Elternlink zurück in die Buchung (Issue #109); danach verspräche der Link, was die Seite nicht
 * hält. Entschieden wird hier, beim Schreiben — der Versand liest es nur ab.
 */
public record AusfallRecorded(List<BuchungId> buchungen, boolean nachbuchbar)
    implements DomainEvent {

  public AusfallRecorded {
    buchungen = List.copyOf(buchungen);
    if (buchungen.isEmpty()) {
      throw new IllegalArgumentException("Ein Ausfall ohne stornierte Buchung wird nicht gemeldet");
    }
  }
}
