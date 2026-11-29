package de.openclassware.elternsprechtag.sprechtag.domain;

/** The Erinnerung of a zugesagte Buchung was marked as sent (Issue #107). */
public record BuchungReminded(TerminId termin, BuchungId buchung) implements DomainEvent {}
