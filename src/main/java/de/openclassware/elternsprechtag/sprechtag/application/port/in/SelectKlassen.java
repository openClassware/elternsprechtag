package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Use case: the Klassen a Sprechtag selects from — for the edit form.
 *
 * <p>The Klassen belong to the Schulorganisation; this context only reads them. That the user
 * interface nevertheless gets them through a use case of this context keeps the rule "presenters
 * call exclusively use case ports" and makes the boundary visible in exactly one place.
 */
public interface SelectKlassen {

  /**
   * The Klassen that are selectable — ascending by name: the active ones, <b>supplemented with
   * those already selected</b>, even if one of them has been stillgelegt in the meantime.
   *
   * <p>The supplement is the point. A form does not display a selection, it <em>is</em> the
   * selection: what it does not offer, it cannot write back when saving either. If it offered only
   * the active Klassen, an Entwurf would silently lose a Klasse stillgelegt in the meantime at the
   * next save — even if the Organizer only changed the title. Whoever wants to take a Klasse out of
   * a Sprechtag should remove the check mark, not wait until the form does it for them.
   *
   * @param alreadySelected the Klassen of the edited Sprechtag; empty when creating
   */
  List<KlasseOption> selectableKlassen(Collection<UUID> alreadySelected);

  /** A selectable Klasse — id and display name, no view needs more. */
  record KlasseOption(UUID id, String name) {}
}
