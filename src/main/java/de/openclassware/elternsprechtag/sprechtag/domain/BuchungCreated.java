package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * A Buchung was zugesagt on a Termin. Fine-grained and raised by {@link Termin}, because several
 * ways lead to the same change of state (submit by the Eltern, Nachtragen by the Organizer,
 * Umbuchen) and all are meant to trigger the same Buchungsbestätigung.
 */
public record BuchungCreated(TerminId termin, BuchungId buchung) implements DomainEvent {}
