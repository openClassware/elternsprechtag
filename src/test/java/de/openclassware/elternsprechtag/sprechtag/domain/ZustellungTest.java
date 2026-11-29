package de.openclassware.elternsprechtag.sprechtag.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class ZustellungTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 7, 1, 9, 30);

  @Test
  void fehlgeschlagen_means_theFamilieGotNothing() {
    Zustellung zustellung =
        Zustellung.record(
            BuchungId.generate(), MailType.ABSAGE, ZustellungResult.FEHLGESCHLAGEN, NOW);

    assertThat(zustellung.isFehlgeschlagen()).isTrue();
  }

  @Test
  void abgeschickt_isNotFehlgeschlagen() {
    Zustellung zustellung =
        Zustellung.record(
            BuchungId.generate(), MailType.BESTAETIGUNG, ZustellungResult.ABGESCHICKT, NOW);

    assertThat(zustellung.isFehlgeschlagen()).isFalse();
  }

  @Test
  void record_requiresAllValues() {
    BuchungId buchung = BuchungId.generate();

    assertThatThrownBy(
            () -> Zustellung.record(null, MailType.ABSAGE, ZustellungResult.ABGESCHICKT, NOW))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(
            () -> Zustellung.record(buchung, null, ZustellungResult.ABGESCHICKT, NOW))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> Zustellung.record(buchung, MailType.ABSAGE, null, NOW))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(
            () -> Zustellung.record(buchung, MailType.ABSAGE, ZustellungResult.ABGESCHICKT, null))
        .isInstanceOf(NullPointerException.class);
  }
}
