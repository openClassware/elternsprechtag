package de.openclassware.elternsprechtag.sprechtag.domain;

/**
 * Der Slot ist vom Organizer aus dem Angebot genommen ({@link Availability#ENTFAELLT}). Bewusst
 * nicht derselbe Fall wie „belegt": Hier wird auch später niemand buchen können.
 */
public class TerminEntfallenException extends RuntimeException {

  public TerminEntfallenException(String message) {
    super(message);
  }
}
