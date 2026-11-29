package de.openclassware.elternsprechtag.schulorganisation.domain;

/** Ein Stammdatum, auf das sich ein Aufruf beruft, gibt es nicht (mehr). */
public class StammdatumNotFoundException extends RuntimeException {

  public StammdatumNotFoundException(String message) {
    super(message);
  }
}
