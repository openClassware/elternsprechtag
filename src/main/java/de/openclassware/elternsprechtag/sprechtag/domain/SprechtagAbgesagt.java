package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * A veröffentlichter Sprechtag was abgesagt. Carries only the id — whoever hangs on it (the
 * dispatch to the affected Eltern) determines the necessary data themselves.
 */
public record SprechtagAbgesagt(SprechtagId sprechtag) implements DomainEvent {}
