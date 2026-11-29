package de.openclassware.elternsprechtag.schulorganisation.domain;

/**
 * Marks the aggregate roots of this context. They carry no common base class: unlike in the
 * Sprechtag context, no aggregate raises domain events here — Stammdaten change without anyone
 * having to react to it.
 *
 * <p>The marker is no end in itself, though. The architecture rule "aggregates reference each other
 * exclusively through typed ids" ({@code ArchitectureTest}) hangs on it, and it answers, while
 * reading, the question of where an aggregate boundary runs — in a context whose four roots would
 * otherwise look like four table rows.
 *
 * <p>Deliberately <b>not</b> the {@code AggregateRoot} of the Sprechtag context: no common
 * supertype crosses the context boundary, otherwise the boundary would be none (ADR 0003).
 */
public interface Aggregate {}
