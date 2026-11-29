package de.openclassware.elternsprechtag.sprechtag.domain;

/** A zugesagte Buchung was taken back; the Slot is thereby buchbar again. */
public record BuchungStorniert(TerminId termin, BuchungId buchung) implements DomainEvent {}
