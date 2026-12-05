package de.openclassware.elternsprechtag.sprechtag.application.port.in;

import java.time.LocalDate;

/**
 * Use case: which version of the application is running — for the footer of the Organizer area and
 * the line in the start log. The single place both read from.
 */
public interface ViewVersion {

  /** The installed version. */
  Version current();

  /**
   * The version of the build: the short commit SHA plus the build date. A {@code development}
   * build carries neither — no mixed state is a valid record.
   */
  record Version(boolean development, String revision, LocalDate builtOn) {

    public Version {
      if (development) {
        if (revision != null || builtOn != null) {
          throw new IllegalArgumentException(
              "A development version carries neither revision nor build date");
        }
      } else if (revision == null || revision.isBlank() || builtOn == null) {
        throw new IllegalArgumentException(
            "An official version needs a non-empty revision and a build date");
      }
    }

    /** The version of a build without build information. */
    public static Version ofDevelopment() {
      return new Version(true, null, null);
    }
  }
}
