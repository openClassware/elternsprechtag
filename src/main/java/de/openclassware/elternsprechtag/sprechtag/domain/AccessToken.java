package de.openclassware.elternsprechtag.sprechtag.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * The key to the anonymous Zugangs-Link. There are deliberately no Eltern accounts; this value is
 * the only condition for access and must therefore not be empty.
 */
public record AccessToken(String value) {

  public AccessToken {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("An empty Access-Token gives no access");
    }
  }

  public static AccessToken generate() {
    return new AccessToken(UUID.randomUUID().toString());
  }

  public static AccessToken of(String value) {
    return new AccessToken(value);
  }
}
