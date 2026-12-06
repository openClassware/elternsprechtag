package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import java.time.LocalDate;

/**
 * Use case: which version of the application is running. The version is the short commit SHA plus
 * the build date — the same value as the image tag in the registry.
 */
public interface ViewVersion {

  Version current();

  /**
   * Either a development build (no revision, no date) or an official build (both set). A mixed state
   * is not a valid record.
   */
  record Version(boolean development, String revision, LocalDate builtOn) {

    public Version {
      if (development) {
        if (revision != null || builtOn != null) {
          throw new IllegalArgumentException(
              "A development build carries neither revision nor build date");
        }
      } else if (revision == null || revision.isBlank() || builtOn == null) {
        throw new IllegalArgumentException("An official build needs revision and build date");
      }
    }
  }
}
