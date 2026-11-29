package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts.LegalLinks.LegalLink;
import org.junit.jupiter.api.Test;

/** Which footer links appear — without Spring, without Vaadin (Issue #230). */
class LegalLinksTest {

  private static final String IMPRINT = "https://schule.example/impressum";
  private static final String PRIVACY_POLICY = "https://schule.example/datenschutz";

  @Test
  void withoutBothAddresses_noLink() {
    assertThat(LegalLinks.of(null, null)).isEmpty();
  }

  @Test
  void emptyOrBlankAddress_countsAsNotSet() {
    assertThat(LegalLinks.of("", "   ")).isEmpty();
  }

  @Test
  void onlyImprint_onlyItsLink() {
    assertThat(LegalLinks.of(IMPRINT, null))
        .containsExactly(new LegalLink(LegalLinks.IMPRESSUM, IMPRINT));
  }

  @Test
  void onlyPrivacyPolicy_onlyItsLink() {
    assertThat(LegalLinks.of(null, PRIVACY_POLICY))
        .containsExactly(new LegalLink(LegalLinks.DATENSCHUTZERKLAERUNG, PRIVACY_POLICY));
  }

  @Test
  void both_inFixedOrderImprintFirst() {
    assertThat(LegalLinks.of(IMPRINT, PRIVACY_POLICY))
        .containsExactly(
            new LegalLink(LegalLinks.IMPRESSUM, IMPRINT),
            new LegalLink(LegalLinks.DATENSCHUTZERKLAERUNG, PRIVACY_POLICY));
  }

  @Test
  void address_isTrimmed() {
    assertThat(LegalLinks.of("  " + IMPRINT + " ", null))
        .containsExactly(new LegalLink(LegalLinks.IMPRESSUM, IMPRINT));
  }
}
