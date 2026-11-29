package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Der Schlüssel zum anonymen Elternlink. Es gibt bewusst keine Eltern-Accounts; dieser Wert ist die
 * einzige Zugangsbedingung und darf deshalb nicht leer sein.
 */
public record AccessToken(String value) {

  public AccessToken {
    Objects.requireNonNull(value, "wert");
    if (value.isBlank()) {
      throw new IllegalArgumentException("Ein leeres Zugangs-Token gibt keinen Zugang");
    }
  }

  public static AccessToken generate() {
    return new AccessToken(UUID.randomUUID().toString());
  }

  public static AccessToken of(String value) {
    return new AccessToken(value);
  }
}
