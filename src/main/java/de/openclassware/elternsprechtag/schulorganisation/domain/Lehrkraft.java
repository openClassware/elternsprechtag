package de.openclassware.elternsprechtag.schulorganisation.domain;

import static de.openclassware.elternsprechtag.schulorganisation.domain.RequiredText.require;

import java.util.Objects;

/**
 * Die Person, mit der am Sprechtag gesprochen wird — Aggregat-Wurzel über ihren Namen und ihr
 * Kürzel.
 *
 * <p>Sie ist Stammdatum, kein Benutzer: Lehrkräfte haben kein Login, und dieses Aggregat trägt
 * deshalb nichts, was nach einem Konto aussieht (siehe „Auth" in {@code CLAUDE.md}).
 *
 * <p>Ihre Lehraufträge gehören nicht dazu. Ein {@link Lehrauftrag} ist eine eigene Wurzel und
 * verweist per {@link LehrkraftId} hierher — die Lehrkraft kennt sie nicht (ADR 0003). Das ist nicht
 * nur Formsache: Der spätere Stammdaten-Import ändert Namen und Lehraufträge unabhängig
 * voneinander.
 */
public final class Lehrkraft implements Aggregate {

  private final LehrkraftId id;

  /**
   * Der Stand des optimistischen Sperrens, wie er geladen wurde. {@code 0} heißt „noch nie
   * gespeichert". Das Aggregat zählt nicht selbst hoch — das tut der Persistenz-Adapter (ADR 0004).
   */
  private final long version;

  private String firstName;
  private String lastName;
  private String kuerzel;
  private boolean stillgelegt;

  private Lehrkraft(
      LehrkraftId id,
      long version,
      String firstName,
      String lastName,
      String kuerzel,
      boolean stillgelegt) {
    this.id = Objects.requireNonNull(id, "id");
    this.version = version;
    this.firstName = require(firstName, "Vorname");
    this.lastName = require(lastName, "Nachname");
    this.kuerzel = require(kuerzel, "Kürzel");
    this.stillgelegt = stillgelegt;
  }

  /** Eine neue Lehrkraft. */
  public static Lehrkraft create(String firstName, String lastName, String kuerzel) {
    return new Lehrkraft(LehrkraftId.generate(), 0L, firstName, lastName, kuerzel, false);
  }

  /**
   * Setzt eine gespeicherte Lehrkraft unverändert wieder zusammen — für den Persistenz-Adapter.
   * Prüft keine Übergänge: Eine stillgelegte Lehrkraft muss zurückkommen können, sonst ließe sich
   * keine alte Auswertung mehr lesen.
   */
  public static Lehrkraft reconstitute(
      LehrkraftId id,
      long version,
      String firstName,
      String lastName,
      String kuerzel,
      boolean stillgelegt) {
    return new Lehrkraft(id, version, firstName, lastName, kuerzel, stillgelegt);
  }

  /** Namen und Kürzel korrigieren — Heirat, Tippfehler, ein neues Kürzel nach Kollision. */
  public void rename(String firstName, String lastName, String kuerzel) {
    if (stillgelegt) {
      throw new StammdatumStillgelegtException(
          "Stillgelegte Lehrkraft lässt sich nicht mehr ändern: " + this.kuerzel);
    }
    this.firstName = require(firstName, "Vorname");
    this.lastName = require(lastName, "Nachname");
    this.kuerzel = require(kuerzel, "Kürzel");
  }

  /**
   * Nimmt die Lehrkraft aus dem laufenden Betrieb, ohne sie zu löschen. Zweimal stilllegen ist kein
   * Fehler — der spätere Import darf denselben Abgleich wiederholen, ohne dass es knallt.
   */
  public void stilllegen() {
    this.stillgelegt = true;
  }

  public LehrkraftId id() {
    return id;
  }

  public long version() {
    return version;
  }

  public String firstName() {
    return firstName;
  }

  public String lastName() {
    return lastName;
  }

  public String kuerzel() {
    return kuerzel;
  }

  public boolean isStillgelegt() {
    return stillgelegt;
  }

  /** Wie die Oberfläche die Lehrkraft nennt. */
  public String displayName() {
    return firstName + " " + lastName;
  }
}
