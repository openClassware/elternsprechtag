package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * A Slot is cancelled — the intention of the Organizer, no consequence of a Buchung (Issue #156).
 * An active Buchung hanging on it is storniert in the same aggregate operation and raises its own
 * {@link BuchungStorniert}.
 */
public record TerminEntfallen(TerminId termin) implements DomainEvent {}
