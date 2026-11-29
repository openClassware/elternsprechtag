package de.openclassware.elternsprechtag.sprechtag.adapter;

import java.net.URI;
import java.net.URISyntaxException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The one place that builds the Zugangs-Link of a Sprechtag (Issue #109) — from the configured
 * public base URL and the Access-Token. The link to share in the user interface and the link in the
 * Ausfall mail are thereby the same; the Organizer sees in advance what the Familien get.
 *
 * <p>Deliberately not from {@code window.location.origin}: the Organizer possibly sits in the
 * internal network under another address than the Eltern, and a mail has no browser at all. The
 * base URL is therefore mandatory — without it or with an unusable one the application does not
 * start, instead of silently sending wrong links.
 */
@Component
public class ZugangsLink {

  /**
   * The path of the view of the Eltern — at the same time its route, so that link and route do not
   * diverge.
   */
  public static final String PATH = "elternsprechtag";

  private static final String PROPERTY = "elternsprechtag.oeffentliche-url";

  private final String baseUrl;

  ZugangsLink(@Value("${" + PROPERTY + ":}") String publicUrl) {
    this.baseUrl = check(publicUrl);
  }

  /** The absolute Zugangs-Link for this Access-Token. */
  public String urlFor(String accessToken) {
    return baseUrl + "/" + PATH + "/" + accessToken;
  }

  /**
   * Set, absolute, {@code http} or {@code https}, with a host and without query or fragment. A path
   * is allowed (operation under a subpath), trailing {@code /} are dropped.
   */
  private static String check(String publicUrl) {
    String value = publicUrl == null ? "" : publicUrl.trim();
    if (value.isEmpty()) {
      throw new IllegalStateException(
          PROPERTY
              + " is not set (environment variable ELTERNSPRECHTAG_OEFFENTLICHE_URL) — the"
              + " public address under which the Eltern reach the application, e.g."
              + " https://elternsprechtag.schule.de");
    }
    URI uri;
    try {
      uri = new URI(value);
    } catch (URISyntaxException e) {
      throw unusable(value);
    }
    String scheme = uri.getScheme();
    boolean webAddress = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
    if (!webAddress
        || uri.getHost() == null
        || uri.getQuery() != null
        || uri.getFragment() != null) {
      throw unusable(value);
    }
    while (value.endsWith("/")) {
      value = value.substring(0, value.length() - 1);
    }
    return value;
  }

  private static IllegalStateException unusable(String value) {
    return new IllegalStateException(
        PROPERTY
            + " is not an absolute http(s) address without query and fragment: "
            + value);
  }
}
