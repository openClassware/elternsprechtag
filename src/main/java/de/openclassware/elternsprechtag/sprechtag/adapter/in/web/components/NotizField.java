package de.openclassware.elternsprechtag.sprechtag.adapter.in.web.components;

import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.data.value.ValueChangeMode;
import java.util.function.Consumer;

/**
 * Notiz field of the opened Lehrkraft. It is there from the start but stays greyed out until a
 * Termin is selected — without a Termin there is no Buchung the Notiz could hang on, and greyed out
 * shows that instead of letting the field appear out of nowhere only later.
 *
 * <p>It writes back into the cart model through {@code onChange} at every keystroke, so that
 * nothing gets lost when switching panels.
 */
public class NotizField extends TextArea {

  /** Character limit of a Notiz; matches the column length in the Buchung. */
  private static final int MAX_LENGTH = 500;

  public NotizField(String value, boolean enabled, Consumer<String> onChange) {
    setLabel(getTranslation("elternsprechtag.notiz.label"));
    addClassName("elternsprechtag-view__notiz-field");
    setPlaceholder(getTranslation("elternsprechtag.notiz.placeholder"));
    setWidthFull();
    setMaxLength(MAX_LENGTH);
    setValue(value);
    setEnabled(enabled);
    setValueChangeMode(ValueChangeMode.EAGER);
    addValueChangeListener(event -> onChange.accept(event.getValue()));
  }
}
