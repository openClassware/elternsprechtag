package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts;

import java.util.ArrayList;
import java.util.List;

/**
 * Welche Links der Footer jeder Web-View zeigt (Issue #230): Impressum und Datenschutzerklärung,
 * jeweils nur, wenn ihre Adresse konfiguriert ist. Vaadin-frei, damit die Entscheidung ohne
 * Spring und ohne Oberfläche testbar bleibt.
 */
final class LegalLinks {

  static final String IMPRESSUM = "footer.imprint";
  static final String DATENSCHUTZERKLAERUNG = "footer.privacy-policy";

  /** Ein Footer-Link: Übersetzungsschlüssel des Linktexts und Zieladresse. */
  record LegalLink(String textKey, String url) {}

  private LegalLinks() {}

  /** Die Links in fester Reihenfolge; fehlt eine Adresse oder ist sie leer, entfällt ihr Link. */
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
