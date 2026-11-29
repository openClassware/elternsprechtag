package de.openclassware.elternsprechtag.sprechtag.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Der Elternlink aus der konfigurierten öffentlichen Adresse (Issue #109). Die Prüfung im
 * Konstruktor ist zugleich die Startprüfung: {@link ZugangsLink} ist ein Singleton, und ein Fehler
 * hier lässt den Spring-Kontext nicht hochkommen.
 */
class ZugangsLinkTest {

  @Test
  void urlFor_buildsTheAbsoluteLinkFromAddressAndToken() {
    ZugangsLink link = new ZugangsLink("https://elternsprechtag.schule.de");

    assertThat(link.urlFor("Ab3x")).isEqualTo("https://elternsprechtag.schule.de/elternsprechtag/Ab3x");
  }

  @Test
  void urlFor_trailingSlash_isDropped() {
    ZugangsLink link = new ZugangsLink(" https://schule.de/ ");

    assertThat(link.urlFor("Ab3x")).isEqualTo("https://schule.de/elternsprechtag/Ab3x");
  }

  @Test
  void urlFor_subpathAndPort_arePreserved() {
    ZugangsLink link = new ZugangsLink("http://localhost:8080/sprechtag");

    assertThat(link.urlFor("Ab3x")).isEqualTo("http://localhost:8080/sprechtag/elternsprechtag/Ab3x");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   "})
  void withoutAddress_failsPointingToTheSetting(String address) {
    assertThatThrownBy(() -> new ZugangsLink(address))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("elternsprechtag.oeffentliche-url")
        .hasMessageContaining("ELTERNSPRECHTAG_OEFFENTLICHE_URL");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "elternsprechtag.schule.de",
        "/elternsprechtag",
        "ftp://schule.de",
        "https://",
        "https://schule.de?x=1",
        "https://schule.de#anker",
        "https://schule de"
      })
  void unusableAddress_fails(String address) {
    assertThatThrownBy(() -> new ZugangsLink(address))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("elternsprechtag.oeffentliche-url");
  }
}
