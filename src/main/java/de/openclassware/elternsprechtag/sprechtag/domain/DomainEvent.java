package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * Something that has happened in the domain. Aggregates raise fine-grained domain events; a use
 * case pulls them and bundles them into an operation-level domain event the dispatch hangs on (ADR
 * 0003).
 */
public interface DomainEvent {}
