package de.openclassware.elternsprechtag.sprechtag.domain;

/** A Sprechtag is veröffentlicht: from now on the Zugangs-Link works, and the Rahmen is frozen. */
public record SprechtagVeroeffentlicht(SprechtagId sprechtag) implements DomainEvent {}
