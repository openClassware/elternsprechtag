package de.openclassware.elternsprechtag.sprechtag.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.Buchen.BuchungsWunsch;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.LehrkraftOption;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.ViewBuchungOptions.SlotOption;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.BuchungsvorgangSession.SlotState;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.BuchungsvorgangSession.Availability;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit-Tests des Vaadin-freien Buchungs-„Warenkorbs". Deckt die aus dem View gezogene
 * Entscheidungslogik ab: Slot-Zustand inkl. Zeitkonflikt, Verfügbarkeit je Lehrkraft, Aufräumen
 * nach Konflikt, Anfrage-Bau.
 */
class BuchungsvorgangSessionTest {

  private static SlotOption slot(LocalTime time, boolean buchbar) {
    return new SlotOption(UUID.randomUUID(), time, buchbar);
  }

  private static LehrkraftOption lehrkraft(String kuerzel, SlotOption... slots) {
    return new LehrkraftOption(
        UUID.randomUUID(),
        UUID.randomUUID(),
        kuerzel,
        "Lehrkraft " + kuerzel,
        List.of("Fach"),
        List.of(slots));
  }

  @Test
  void slotState_notBuchbarerSlot_isNotBuchbar() {
    SlotOption notBuchbar = slot(LocalTime.of(14, 0), false);
    LehrkraftOption a = lehrkraft("A", notBuchbar);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a));
    session.setActive(a);

    assertThat(session.slotState(notBuchbar)).isEqualTo(SlotState.NOT_BUCHBAR);
  }

  @Test
  void slotState_selectedSlot_isSelected() {
    SlotOption buchbar = slot(LocalTime.of(14, 0), true);
    LehrkraftOption a = lehrkraft("A", buchbar);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a));
    session.setActive(a);
    session.select(buchbar);

    assertThat(session.slotState(buchbar)).isEqualTo(SlotState.SELECTED);
  }

  @Test
  void slotState_sameTimeAtOtherLehrkraft_isZeitkonflikt() {
    SlotOption aSlot = slot(LocalTime.of(14, 0), true);
    SlotOption bSlot = slot(LocalTime.of(14, 0), true); // andere Lehrkraft, gleiche Zeit
    SlotOption bSlotLater = slot(LocalTime.of(14, 15), true);
    LehrkraftOption a = lehrkraft("A", aSlot);
    LehrkraftOption b = lehrkraft("B", bSlot, bSlotLater);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a, b));

    // Bei A den 14:00-Slot wählen ...
    session.setActive(a);
    session.select(aSlot);

    // ... dann bei B: 14:00 kollidiert, 14:15 ist frei.
    session.setActive(b);
    assertThat(session.slotState(bSlot)).isEqualTo(SlotState.ZEITKONFLIKT);
    assertThat(session.slotState(bSlotLater)).isEqualTo(SlotState.BUCHBAR);
  }

  @Test
  void reload_dropsMeanwhileVergebenenSlotFromSelection() {
    SlotOption buchbar = slot(LocalTime.of(14, 0), true);
    LehrkraftOption a = lehrkraft("A", buchbar);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a));
    session.setActive(a);
    session.select(buchbar);
    assertThat(session.hasSelection()).isTrue();

    // Derselbe Termin ist jetzt belegt -> Auswahl muss verworfen werden.
    SlotOption notBuchbar = new SlotOption(buchbar.terminId(), buchbar.time(), false);
    session.reload(List.of(lehrkraftWithId(a, notBuchbar)));

    assertThat(session.hasSelection()).isFalse();
  }

  @Test
  void reload_dropsVanishedLehrkraftFromSelection() {
    SlotOption buchbar = slot(LocalTime.of(14, 0), true);
    LehrkraftOption a = lehrkraft("A", buchbar);
    LehrkraftOption b = lehrkraft("B", slot(LocalTime.of(14, 0), true));
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a, b));
    session.setActive(a);
    session.select(buchbar);

    // A fehlt in den neuen Optionen -> ihre Auswahl fällt raus, active wird null.
    session.reload(List.of(b));

    assertThat(session.hasSelection()).isFalse();
    assertThat(session.active()).isNull();
  }

  @Test
  void toWuensche_givesEachWunschTheNotizOfItsLehrkraft() {
    SlotOption aSlot = slot(LocalTime.of(14, 0), true);
    SlotOption bSlot = slot(LocalTime.of(14, 15), true);
    LehrkraftOption a = lehrkraft("A", aSlot);
    LehrkraftOption b = lehrkraft("B", bSlot);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a, b));
    session.setActive(a);
    session.select(aSlot);
    session.setNotiz(a.lehrauftragId(), "Anliegen A");
    session.setActive(b);
    session.select(bSlot);

    assertThat(session.selectionCount()).isEqualTo(2);
    // Jede Notiz hängt an ihrer Lehrkraft; wer keine geschrieben hat, bucht ohne.
    assertThat(session.toWuensche())
        .containsExactly(
            new BuchungsWunsch(a.lehrauftragId(), aSlot.terminId(), "Anliegen A"),
            new BuchungsWunsch(b.lehrauftragId(), bSlot.terminId(), null));
  }

  @Test
  void setNotiz_blankTextCountsAsNoNotiz() {
    SlotOption buchbar = slot(LocalTime.of(14, 0), true);
    LehrkraftOption a = lehrkraft("A", buchbar);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a));
    session.setActive(a);
    session.select(buchbar);
    session.setNotiz(a.lehrauftragId(), "   ");

    assertThat(session.notiz(a.lehrauftragId())).isEmpty();
    assertThat(session.toWuensche())
        .containsExactly(new BuchungsWunsch(a.lehrauftragId(), buchbar.terminId(), null));
  }

  @Test
  void setNotiz_keepsText_andTrimsOnlyOnBuchen() {
    SlotOption buchbar = slot(LocalTime.of(14, 0), true);
    LehrkraftOption a = lehrkraft("A", buchbar);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a));
    session.setActive(a);
    session.select(buchbar);

    // Während des Tippens bleibt der Text unangetastet, sonst liefen Feld und Modell auseinander.
    session.setNotiz(a.lehrauftragId(), "  Anliegen A  ");
    assertThat(session.notiz(a.lehrauftragId())).isEqualTo("  Anliegen A  ");

    // Beschnitten wird erst an der Grenze zum Service.
    assertThat(session.toWuensche())
        .containsExactly(new BuchungsWunsch(a.lehrauftragId(), buchbar.terminId(), "Anliegen A"));
  }

  @Test
  void setNotiz_withoutSelection_hasNoEffect() {
    SlotOption buchbar = slot(LocalTime.of(14, 0), true);
    LehrkraftOption a = lehrkraft("A", buchbar);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a));

    session.setNotiz(a.lehrauftragId(), "Anliegen ohne Termin");

    assertThat(session.notiz(a.lehrauftragId())).isEmpty();
    assertThat(session.hasSelection()).isFalse();
  }

  @Test
  void select_changingSlotWithinSameLehrkraft_keepsNotiz() {
    SlotOption early = slot(LocalTime.of(14, 0), true);
    SlotOption late = slot(LocalTime.of(14, 15), true);
    LehrkraftOption a = lehrkraft("A", early, late);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a));
    session.setActive(a);
    session.select(early);
    session.setNotiz(a.lehrauftragId(), "Anliegen A");

    session.select(late);

    assertThat(session.selectedSlot(a.lehrauftragId())).isEqualTo(late);
    assertThat(session.notiz(a.lehrauftragId())).isEqualTo("Anliegen A");
  }

  @Test
  void deselect_silentlyDiscardsNotiz() {
    SlotOption buchbar = slot(LocalTime.of(14, 0), true);
    LehrkraftOption a = lehrkraft("A", buchbar);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a));
    session.setActive(a);
    session.select(buchbar);
    session.setNotiz(a.lehrauftragId(), "Anliegen A");

    session.deselect();

    assertThat(session.notiz(a.lehrauftragId())).isEmpty();
  }

  @Test
  void remove_discardsNotizOfRow() {
    SlotOption buchbar = slot(LocalTime.of(14, 0), true);
    LehrkraftOption a = lehrkraft("A", buchbar);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a));
    session.setActive(a);
    session.select(buchbar);
    session.setNotiz(a.lehrauftragId(), "Anliegen A");

    session.remove(a.lehrauftragId());

    assertThat(session.notiz(a.lehrauftragId())).isEmpty();
  }

  @Test
  void reset_discardsAllNotizen() {
    SlotOption buchbar = slot(LocalTime.of(14, 0), true);
    LehrkraftOption a = lehrkraft("A", buchbar);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a));
    session.setActive(a);
    session.select(buchbar);
    session.setNotiz(a.lehrauftragId(), "Anliegen A");

    session.reset(List.of(a));

    assertThat(session.notiz(a.lehrauftragId())).isEmpty();
  }

  @Test
  void reload_keepsNotizenOfValidSelectionsAndDiscardsThoseOfDroppedOnes() {
    SlotOption aSlot = slot(LocalTime.of(14, 0), true);
    SlotOption bSlot = slot(LocalTime.of(14, 15), true);
    LehrkraftOption a = lehrkraft("A", aSlot);
    LehrkraftOption b = lehrkraft("B", bSlot);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a, b));
    session.setActive(a);
    session.select(aSlot);
    session.setNotiz(a.lehrauftragId(), "Anliegen A");
    session.setActive(b);
    session.select(bSlot);
    session.setNotiz(b.lehrauftragId(), "Anliegen B");

    // A ist zwischenzeitlich vergeben, B bleibt frei.
    session.reload(
        List.of(
            lehrkraftWithId(a, new SlotOption(aSlot.terminId(), aSlot.time(), false)),
            lehrkraftWithId(b, bSlot)));

    assertThat(session.notiz(a.lehrauftragId())).isEmpty();
    assertThat(session.notiz(b.lehrauftragId())).isEqualTo("Anliegen B");
  }

  @Test
  void reset_discardsSelectionAndActiveLehrkraft() {
    SlotOption buchbar = slot(LocalTime.of(14, 0), true);
    LehrkraftOption a = lehrkraft("A", buchbar);
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a));
    session.setActive(a);
    session.select(buchbar);

    session.reset(List.of());

    assertThat(session.hasSelection()).isFalse();
    assertThat(session.active()).isNull();
    assertThat(session.hasOptions()).isFalse();
  }

  @Test
  void availability_oneBuchbarerSlot_isBuchbar() {
    LehrkraftOption a =
        lehrkraft("A", slot(LocalTime.of(14, 0), false), slot(LocalTime.of(14, 15), true));

    assertThat(new BuchungsvorgangSession().availability(a)).isEqualTo(Availability.BUCHBAR);
  }

  @Test
  void availability_noSlotBuchbar_isNoneBuchbar() {
    // Ob vergeben oder entfallen, sagt der Port nicht — beides ist „nicht buchbar".
    LehrkraftOption a =
        lehrkraft("A", slot(LocalTime.of(14, 0), false), slot(LocalTime.of(14, 15), false));

    assertThat(new BuchungsvorgangSession().availability(a)).isEqualTo(Availability.NONE_BUCHBAR);
  }

  @Test
  void availability_withoutSlots_hasNoTermine() {
    LehrkraftOption a = lehrkraft("A");

    assertThat(new BuchungsvorgangSession().availability(a)).isEqualTo(Availability.NO_TERMINE);
  }

  @Test
  void availability_zeitkonfliktWithOwnSelection_staysBuchbar() {
    // Die Aussage gilt der Lehrkraft, nicht dem Warenkorb: B ist frei, nur nicht um 14:00.
    SlotOption aSlot = slot(LocalTime.of(14, 0), true);
    LehrkraftOption a = lehrkraft("A", aSlot);
    LehrkraftOption b = lehrkraft("B", slot(LocalTime.of(14, 0), true));
    BuchungsvorgangSession session = new BuchungsvorgangSession();
    session.reset(List.of(a, b));
    session.setActive(a);
    session.select(aSlot);
    session.setActive(b);

    assertThat(session.availability(b)).isEqualTo(Availability.BUCHBAR);
  }

  /** Erzeugt eine Lehrkraft mit derselben lehrauftragId wie {@code template}, aber neuen Slots. */
  private static LehrkraftOption lehrkraftWithId(LehrkraftOption template, SlotOption... slots) {
    return new LehrkraftOption(
        template.lehrauftragId(),
        template.lehrkraftId(),
        template.kuerzel(),
        template.lehrkraftName(),
        template.faecher(),
        List.of(slots));
  }
}
