package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.SlotRow;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.RecordAusfall.SlotState;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit-Tests des Vaadin-freien Auswahl-Modells des Ausfall-Dialogs (Issue #156): Auswählen und
 * Abwählen, „alle auswählen", bereits entfallene Slots sind nicht wählbar, und eine Familie mit
 * zwei betroffenen Slots zählt als eine Familie.
 */
class AusfallSelectionTest {

  private static SlotRow buchbar(LocalTime time) {
    return new SlotRow(UUID.randomUUID(), time, SlotState.BUCHBAR, null, null, null);
  }

  private static SlotRow vergeben(LocalTime time, String familie) {
    return new SlotRow(
        UUID.randomUUID(),
        time,
        SlotState.VERGEBEN,
        "Kind " + familie,
        "Eltern " + familie,
        familie);
  }

  private static SlotRow entfallen(LocalTime time) {
    return new SlotRow(UUID.randomUUID(), time, SlotState.ENTFALLEN, null, null, null);
  }

  @Test
  void newSelection_isEmpty() {
    AusfallSelection selection = new AusfallSelection(List.of(buchbar(LocalTime.of(14, 0))));

    assertThat(selection.hasSelection()).isFalse();
    assertThat(selection.terminCount()).isZero();
    assertThat(selection.empfaengerCount()).isZero();
  }

  @Test
  void toggle_selectsAndRevokes() {
    SlotRow slot = buchbar(LocalTime.of(14, 0));
    AusfallSelection selection = new AusfallSelection(List.of(slot));

    selection.toggle(slot);
    assertThat(selection.isSelected(slot)).isTrue();
    assertThat(selection.terminCount()).isEqualTo(1);

    selection.toggle(slot);
    assertThat(selection.isSelected(slot)).isFalse();
    assertThat(selection.hasSelection()).isFalse();
  }

  @Test
  void toggle_entfallenerSlot_staysUntouched() {
    SlotRow slot = entfallen(LocalTime.of(14, 0));
    AusfallSelection selection = new AusfallSelection(List.of(slot));

    selection.toggle(slot);

    assertThat(selection.isSelectable(slot)).isFalse();
    assertThat(selection.isSelected(slot)).isFalse();
  }

  @Test
  void selectAll_selectsOnlySelectableSlots() {
    SlotRow buchbarerSlot = buchbar(LocalTime.of(14, 0));
    SlotRow vergebenerSlot = vergeben(LocalTime.of(14, 15), "mueller@example.com");
    SlotRow entfallenerSlot = entfallen(LocalTime.of(14, 30));
    AusfallSelection selection =
        new AusfallSelection(List.of(buchbarerSlot, vergebenerSlot, entfallenerSlot));

    selection.selectAll();

    assertThat(selection.isSelected(buchbarerSlot)).isTrue();
    assertThat(selection.isSelected(vergebenerSlot)).isTrue();
    assertThat(selection.isSelected(entfallenerSlot)).isFalse();
    assertThat(selection.terminCount()).isEqualTo(2);
  }

  @Test
  void selectNone_clearsSelection() {
    SlotRow slot = buchbar(LocalTime.of(14, 0));
    AusfallSelection selection = new AusfallSelection(List.of(slot));
    selection.selectAll();

    selection.selectNone();

    assertThat(selection.hasSelection()).isFalse();
  }

  @Test
  void empfaengerCount_twoSlotsOfSameFamilie_countOnce() {
    SlotRow firstSlot = vergeben(LocalTime.of(14, 0), "mueller@example.com");
    SlotRow secondSlot = vergeben(LocalTime.of(14, 15), "mueller@example.com");
    SlotRow otherFamilie = vergeben(LocalTime.of(14, 30), "schmidt@example.com");
    AusfallSelection selection =
        new AusfallSelection(List.of(firstSlot, secondSlot, otherFamilie));

    selection.toggle(firstSlot);
    selection.toggle(secondSlot);

    assertThat(selection.terminCount()).isEqualTo(2);
    assertThat(selection.empfaengerCount()).isEqualTo(1);
  }

  @Test
  void empfaengerCount_buchbarerSlotWithoutEmpfaengerKey_doesNotCount() {
    SlotRow slot = buchbar(LocalTime.of(14, 0));
    AusfallSelection selection = new AusfallSelection(List.of(slot));

    selection.toggle(slot);

    assertThat(selection.terminCount()).isEqualTo(1);
    assertThat(selection.empfaengerCount()).isZero();
  }

  @Test
  void selectedTerminIds_returnsExactlyTheSelectedOnes() {
    SlotRow a = buchbar(LocalTime.of(14, 0));
    SlotRow b = buchbar(LocalTime.of(14, 15));
    AusfallSelection selection = new AusfallSelection(List.of(a, b));

    selection.toggle(a);

    assertThat(selection.selectedTerminIds()).containsExactly(a.terminId());
  }
}
