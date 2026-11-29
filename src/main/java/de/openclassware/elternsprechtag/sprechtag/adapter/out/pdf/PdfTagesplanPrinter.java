package de.openclassware.elternsprechtag.sprechtag.adapter.out.pdf;

import com.vaadin.flow.i18n.DefaultI18NProvider;
import com.vaadin.flow.i18n.I18NProvider;
import de.openclassware.elternsprechtag.sprechtag.application.port.in.PrintTagesplan.PrintedFile;
import de.openclassware.elternsprechtag.sprechtag.application.port.out.TagesplanPrinter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.stereotype.Component;

/**
 * Fulfills {@link TagesplanPrinter}: one PDF per sheet through {@link TagesplanPdf}, bundled as a
 * ZIP, the names through {@link FileNames}.
 *
 * <p>The {@link I18NProvider} is created here itself instead of being injected — the same way as in
 * the mail text, and for the same reason: printing happens without a Vaadin {@code UI} context, and
 * the adapter should also stand in a slice test without Vaadin wiring.
 */
@Component
class PdfTagesplanPrinter implements TagesplanPrinter {

  static final String ZIP = "application/zip";

  private final I18NProvider i18n = new DefaultI18NProvider(List.of(Locale.GERMANY));

  @Override
  public PrintedFile printBundle(Header header, List<Sheet> sheets, LocalDateTime asOf) {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    TagesplanPdf pdf = new TagesplanPdf(i18n);
    // UTF-8 sets the language flag of the entries — umlauts in the names thereby survive the
    // Windows Explorer, too.
    try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
      Set<String> taken = new HashSet<>();
      for (Sheet sheet : sheets) {
        String name = FileNames.unique(FileNames.plan(header, sheet, asOf), taken);
        zip.putNextEntry(new ZipEntry(name));
        zip.write(pdf.render(header, sheet, asOf));
        zip.closeEntry();
      }
    } catch (IOException error) {
      throw new UncheckedIOException(error);
    }
    String word = i18n.getTranslation("print.file.tagesplaene", Locale.GERMANY);
    return new PrintedFile(FileNames.plans(header, word, asOf), ZIP, bytes.toByteArray());
  }
}
