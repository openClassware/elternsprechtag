package de.openclassware.elternsprechtag.schulorganisation.application.port.in;

import java.util.UUID;

/**
 * Die Schreibseite dieses Kontexts: Stammdaten anlegen, aktualisieren, stilllegen.
 *
 * <p><b>Heute ruft sie im Betrieb niemand.</b> Sie ist die Naht, an der der Stammdaten-Import
 * andocken wird — der Import selbst gehört nicht zu diesem Ticket (#140), seine Abgleichregeln
 * (Wiedererkennung über eine Fremd-Id, Umgang mit Datensätzen, die im nächsten Export fehlen) werden
 * entschieden, wenn Quellsystem und Format bekannt sind. Dass die Naht trotzdem jetzt entsteht, hat
 * einen Grund: Sie legt fest, dass Stammdaten <em>stillgelegt</em> und nicht gelöscht werden, und
 * diese Entscheidung soll nicht der Import treffen.
 *
 * <p>Bis dahin sind die Service-Tests ihr einziger Aufrufer — sie legen ihre Stammdaten über diese
 * Ports an, sodass der Weg nicht unbenutzt und damit ungeprüft bleibt.
 *
 * <p><b>Warum es kein {@code updateLehrauftrag} gibt:</b> Ein Lehrauftrag ist sein Tripel aus
 * Lehrkraft, Klasse und Fach. Ein anderes Tripel ist ein anderer Lehrauftrag — der alte wird
 * stillgelegt, der neue erteilt. Siehe {@code Lehrauftrag}.
 */
public interface MaintainStammdaten {

  UUID createLehrkraft(String firstName, String lastName, String kuerzel);

  /**
   * @throws de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumNotFoundException
   *     wenn es die Lehrkraft nicht gibt
   * @throws de.openclassware.elternsprechtag.schulorganisation.domain.StammdatumStillgelegtException
   *     wenn sie stillgelegt ist
   */
  void updateLehrkraft(UUID id, String firstName, String lastName, String kuerzel);

  /** Nimmt die Lehrkraft aus dem Angebot, ohne sie zu löschen. Zweimal aufgerufen: unverändert. */
  void lehrkraftStilllegen(UUID id);

  UUID createKlasse(String name);

  void updateKlasse(UUID id, String name);

  void klasseStilllegen(UUID id);

  UUID createFach(String name, String kuerzel);

  void updateFach(UUID id, String name, String kuerzel);

  void fachStilllegen(UUID id);

  /**
   * @throws org.springframework.dao.DuplicateKeyException wenn es das Tripel schon gibt
   */
  UUID lehrauftragErteilen(UUID lehrkraftId, UUID klasseId, UUID fachId);

  void lehrauftragStilllegen(UUID id);
}
