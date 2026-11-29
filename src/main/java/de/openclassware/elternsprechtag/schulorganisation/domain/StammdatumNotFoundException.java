package de.openclassware.elternsprechtag.schulorganisation.domain;

/** A Stammdatum that a call refers to does not exist (any more). */
public class StammdatumNotFoundException extends RuntimeException {

  public StammdatumNotFoundException(String message) {
    super(message);
  }
}
