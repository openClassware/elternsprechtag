package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicLong;

/**
 * {@link BenachrichtigungSender}, der jede Nachricht als Textdatei in ein Verzeichnis legt, statt
 * sie zu versenden. Greift nur ohne SMTP und nur, wenn {@code elternsprechtag.mail.ablage} gesetzt
 * ist — siehe {@link BenachrichtigungConfig}. Gebraucht wird er vom Doku-Lauf: Die Anwender-Doku
 * zeigt die Mails an Eltern im Wortlaut, und der Lauf liest sie hier ab, statt sie abzuschreiben.
 *
 * <p>Je Nachricht eine Datei {@code <Millisekunden>-<Zähler>.txt}: die Zeilen {@code An:} und
 * {@code Betreff:}, eine Leerzeile, dann der Text. Der Name ordnet nach Versandreihenfolge. Die
 * Datei entsteht unter anderem Namen und wird erst fertig umbenannt, damit niemand eine halbe liest.
 */
class FileBenachrichtigungSender implements BenachrichtigungSender {

  private final Path directory;
  private final AtomicLong counter = new AtomicLong();

  FileBenachrichtigungSender(Path directory) {
    this.directory = directory;
  }

  @Override
  public void send(Message message) {
    String name = "%013d-%06d".formatted(System.currentTimeMillis(), counter.incrementAndGet());
    String content =
        "An: " + message.empfaenger() + "\nBetreff: " + message.subject() + "\n\n" + message.text();
    try {
      Files.createDirectories(directory);
      Path temporaryFile = directory.resolve(name + ".schreibt");
      Files.writeString(temporaryFile, content, StandardCharsets.UTF_8);
      Files.move(temporaryFile, directory.resolve(name + ".txt"), StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException e) {
      throw new UncheckedIOException("Nachricht an " + message.empfaenger() + " nicht abgelegt", e);
    }
  }
}
