package de.openclassware.elternsprechtag.sprechtag.adapter.out.mail;

import static org.assertj.core.api.Assertions.assertThat;

import de.openclassware.elternsprechtag.sprechtag.adapter.out.mail.BenachrichtigungSender.Message;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The mail directory without Spring: what the sender writes is read back from the directory. The
 * documentation run (`site/screenshots`) reads the same files — their structure is the contract
 * towards it.
 */
class FileBenachrichtigungSenderTest {

  @TempDir Path directory;

  private static final Message ABSAGE =
      new Message(
          "mueller@example.org",
          "Sprechtag „Frühjahr“ am 12. März 2027 abgesagt",
          "Guten Tag,\n\nder Sprechtag muss leider abgesagt werden.\n\nMit freundlichen Grüßen");

  @Test
  void send_writesEmpfaengerSubjectAndTextToOneFile() throws IOException {
    new FileBenachrichtigungSender(directory).send(ABSAGE);

    assertThat(files()).hasSize(1);
    assertThat(Files.readString(files().get(0), StandardCharsets.UTF_8))
        .isEqualTo(
            """
            An: mueller@example.org
            Betreff: Sprechtag „Frühjahr“ am 12. März 2027 abgesagt

            Guten Tag,

            der Sprechtag muss leider abgesagt werden.

            Mit freundlichen Grüßen""");
  }

  @Test
  void send_writesEachMessageAsItsOwnFile_inDispatchOrder() throws IOException {
    FileBenachrichtigungSender sender = new FileBenachrichtigungSender(directory);
    for (int i = 1; i <= 12; i++) {
      sender.send(new Message("a@example.org", "Betreff " + i, "Text"));
    }

    // The documentation run orders by the file name; so it has to hit the sequence of dispatch even
    // within the same millisecond and across two-digit counters.
    List<String> subjects = files().stream().map(FileBenachrichtigungSenderTest::subject).toList();
    assertThat(subjects)
        .containsExactly(
            "Betreff 1", "Betreff 2", "Betreff 3", "Betreff 4", "Betreff 5", "Betreff 6",
            "Betreff 7", "Betreff 8", "Betreff 9", "Betreff 10", "Betreff 11", "Betreff 12");
  }

  @Test
  void send_createsTheDirectory_ifMissing() throws IOException {
    Path deeper = directory.resolve("doku/mails");

    new FileBenachrichtigungSender(deeper).send(ABSAGE);

    try (Stream<Path> content = Files.list(deeper)) {
      assertThat(content).hasSize(1);
    }
  }

  @Test
  void send_leavesOnlyFinishedTextFiles() throws IOException {
    new FileBenachrichtigungSender(directory).send(ABSAGE);

    // Writing happens under another name first, then comes the renaming: whoever reads the
    // directory never sees a half-written `.txt`.
    try (Stream<Path> content = Files.list(directory)) {
      assertThat(content).allMatch(file -> file.getFileName().toString().endsWith(".txt"));
    }
  }

  private List<Path> files() throws IOException {
    try (Stream<Path> content = Files.list(directory)) {
      return content.filter(file -> file.toString().endsWith(".txt")).sorted().toList();
    }
  }

  private static String subject(Path file) {
    try {
      return Files.readAllLines(file, StandardCharsets.UTF_8)
          .get(1)
          .substring("Betreff: ".length());
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }
}
