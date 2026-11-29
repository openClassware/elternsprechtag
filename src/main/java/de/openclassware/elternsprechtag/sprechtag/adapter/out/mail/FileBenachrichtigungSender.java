package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicLong;

/**
 * {@link BenachrichtigungSender} that puts every message into a directory as a text file instead of
 * sending it. Takes effect only without SMTP and only if {@code elternsprechtag.mail.ablage} is set
 * — see {@link BenachrichtigungConfig}. It is needed by the documentation run: the user
 * documentation shows the mails to Eltern word for word, and the run reads them off here instead of
 * copying them by hand.
 *
 * <p>One file {@code <milliseconds>-<counter>.txt} per message: the lines {@code An:} and {@code
 * Betreff:}, an empty line, then the text. The name orders by the sequence of dispatch. The file
 * comes into being under another name and is renamed only when finished, so that nobody reads half
 * a file.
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
      throw new UncheckedIOException("Message to " + message.empfaenger() + " not written", e);
    }
  }
}
