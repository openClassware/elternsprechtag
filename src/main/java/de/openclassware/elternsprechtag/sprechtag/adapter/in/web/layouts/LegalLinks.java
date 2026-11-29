package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts;

import java.util.ArrayList;
import java.util.List;

/**
 * Which links the footer of every web view shows (Issue #230): imprint and privacy policy, each
 * only if its address is configured. Vaadin-free, so that the decision stays testable without
 * Spring and without user interface.
 */
final class LegalLinks {

  static final String IMPRESSUM = "footer.imprint";
  static final String DATENSCHUTZERKLAERUNG = "footer.privacy-policy";

  /** A footer link: translation key of the link text and target address. */
  record LegalLink(String textKey, String url) {}

  private LegalLinks() {}

  /** The links in fixed order; if an address is missing or empty, its link is left out. */
  static List<LegalLink> of(String impressumUrl, String datenschutzerklaerungUrl) {
    List<LegalLink> links = new ArrayList<>(2);
    add(links, IMPRESSUM, impressumUrl);
    add(links, DATENSCHUTZERKLAERUNG, datenschutzerklaerungUrl);
    return List.copyOf(links);
  }

  private static void add(List<LegalLink> links, String textKey, String url) {
    if (url != null && !url.isBlank()) {
      links.add(new LegalLink(textKey, url.strip()));
    }
  }
}
