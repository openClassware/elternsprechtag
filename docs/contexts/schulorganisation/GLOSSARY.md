# Domänen-Kontext — Schulorganisation

Das Vokabular der **Stammdaten**: wer unterrichtet was in welcher Klasse. Der zweite der beiden
Kontexte des Projekts — die Übersicht steht in [`GLOSSARY-MAP.md`](../../../GLOSSARY-MAP.md), der
andere Kontext in [`../sprechtag/GLOSSARY.md`](../sprechtag/GLOSSARY.md).

**Was hier _nicht_ steht:** Architekturregeln stehen in
[`docs/arc/ARCHITECTURE.md`](../../arc/ARCHITECTURE.md), die Kurzfassung in
[`CLAUDE.md`](../../../CLAUDE.md), einzelne Entscheidungen in [`docs/adr/`](../../adr/).

## Worum es geht

Dieser Kontext beantwortet eine einzige Frage: **Wer unterrichtet was in welcher Klasse?** Er hat
**eine eigene Oberfläche**, die [Stammdatenpflege](#stammdatenpflege) des Organizers
([ADR 0009](../../adr/0009-stammdatenpflege-als-eingangsadapter-der-schulorganisation.md)). Der
Sprechtag-Kontext liest ihn, und zwar nur lesend.

Eine spätere [Schnittstelle](#schnittstelle) zu einem Vorsystem wäre ein zweiter, gleichrangiger
Eingang neben der Stammdatenpflege. Dass der Kontext die Regeln selbst festlegt — allen voran, dass
Stammdaten stillgelegt und nicht gelöscht werden —, liegt daran, dass sonst jeder Eingang sie
nebenbei träfe.

## Glossar

### Lehrkraft

Die Person, mit der am Sprechtag gesprochen wird: Vorname, Nachname, Kürzel.

Lehrkräfte haben **kein Login** — sie sind Stammdaten, keine Benutzer. Siehe Abschnitt „Auth" in
[`ARCHITECTURE.md`](../../arc/ARCHITECTURE.md).

Sprachgebrauch: Überall **Lehrkraft**. Die Tabelle heißt aus historischen Gründen weiterhin
`lehrer`, und ihre Fremdschlüssel heißen `lehrer_id`; das bleibt so, weil ein Umbenennen eine
Migration über Tabellen mit Fremdschlüsseln kostete, ohne dass jemand außerhalb des
Persistenz-Adapters etwas davon hätte. **„Lehrer" steht nur noch dort, wo es den Spaltennamen
meint.**

### Klasse

Eine Schulklasse (`10a`). Ein Sprechtag umfasst eine oder mehrere Klassen — daraus leitet sich ab,
welche Lehrkräfte teilnehmen und welche Gespräche buchbar sind.

Eine Klasse wird **umbenannt**, nicht versetzt: Aus der 5a wird im nächsten Schuljahr *nicht* die
6a, weil die 5a dann von anderen Kindern gebildet wird. Wie der Jahrgangswechsel abläuft,
entscheidet der Import, wenn Quellsystem und Format bekannt sind.

### Fach

Das Unterrichtsfach: Name und Kürzel. Fachlich nur als Teil eines Lehrauftrags relevant — und
trotzdem ein eigener Datensatz, weil es umbenannt und stillgelegt wird, ohne dass ein Lehrauftrag
davon weiß.

Sprachgebrauch: **Kürzel**. Die Spalte heißt `short_name`.

### Lehrauftrag

Die Verknüpfung **Lehrkraft × Klasse × Fach** — „Frau Berg unterrichtet Deutsch in der 5a".

Ein Lehrauftrag **ist** sein Tripel. Wechselt einer der drei Verweise, ist es ein anderer
Lehrauftrag: Der alte wird stillgelegt, der neue erteilt. Es gibt deshalb kein „Lehrauftrag
ändern" — alles andere hieße, den Auftrag „Deutsch in der 5a" still in „Mathe in der 7b" zu
verwandeln, während Buchungen auf ihn zeigen.

Dasselbe Tripel gibt es **höchstens einmal**. Diese Regel steht als Datenbank-Constraint, nicht als
Aggregat-Invariante: Sie spannt über alle Lehraufträge, und ein Aggregat, das sie prüfen wollte,
müsste dafür alle laden.

Aus Sicht des Sprechtag-Kontexts ist der Lehrauftrag das **Buchungsziel** — dort steht, was das
heißt.

### Stilllegen

Der Lebenszyklus, den alle vier Stammdaten teilen: **aktiv ⇄ stillgelegt**. Ein stillgelegter
Datensatz bleibt bestehen, nimmt aber an nichts Neuem mehr teil, und er lässt sich nicht mehr
ändern, bevor er [reaktiviert](#reaktivieren) ist.

Stilllegen ist das Gegenstück zum Löschen, und es ist die tragende Entscheidung dieses Kontexts:

- **Gelöscht wird nicht.** Buchungen und Auswertungen früherer Sprechtage bezeugen die Stammdaten;
  ein gelöschter Datensatz risse Lücken in Vergangenes.
- **Stillgelegt heißt: raus aus dem Angebot.** Eine stillgelegte Lehrkraft steht nicht mehr zur
  Wahl, eine stillgelegte Klasse lässt sich nicht mehr zu einem Sprechtag einladen.
- **Schon Vergebenes bleibt lesbar.** Ein stillgelegter Lehrauftrag ist einzeln weiterhin abrufbar,
  und eine stillgelegte Klasse behält ihren Namen an dem Sprechtag, der sie bereits eingeladen hat.

Dass das überhaupt geht, hängt daran, dass eine **Buchung ihr Ziel einfriert** (siehe
`GLOSSARY-MAP.md`). Ohne das dürfte hier nichts stillgelegt werden.

Zweimal stilllegen ist kein Fehler. Den Weg zurück gibt es: [Reaktivieren](#reaktivieren).

**Stilllegen kaskadiert nicht.** Wer eine Lehrkraft, Klasse oder ein Fach stilllegt, legt ihre
Lehraufträge nicht mit still. Ein Lehrauftrag ist **verdeckt**, sobald einer seiner Bezüge
stillgelegt ist: Er bleibt aktiv, wird aber nicht angeboten.

**Stilllegen ≠ Ausfall.** Der Ausfall einer Lehrkraft gehört zu einem Sprechtag und storniert dort
Buchungen. Stilllegen betrifft die Stammdaten insgesamt und storniert nichts von selbst. Wird mitten
in einem veröffentlichten Sprechtag stillgelegt, bleiben bestehende Buchungen gültig (ihr Ziel ist
eingefroren); nur freie Termine werden nicht mehr angeboten. Wen der Organizer informieren will,
storniert er selbst oder meldet den Ausfall.

### Reaktivieren

Das Gegenstück zum Stilllegen: Ein stillgelegter Datensatz kommt **mit derselben Identität**
zurück, damit ein Fehlklick oder die Rückkehr aus der Elternzeit keine Termine und Einladungen
laufender Sprechtage kostet. Zweimal reaktivieren ist kein Fehler.

Es scheitert, wenn inzwischen ein aktiver Datensatz mit demselben Kürzel oder Namen
([Eindeutigkeit](#eindeutigkeit)) existiert. Einen Lehrauftrag lässt sich nur reaktivieren, wenn
Lehrkraft, Klasse und Fach aktiv sind und dasselbe Tripel nicht schon aktiv besteht.

### Eindeutigkeit

Unter den **aktiven** Datensätzen, **ohne Rücksicht auf Groß- und Kleinschreibung**, sind eindeutig:
das Kürzel der Lehrkraft, der Name der Klasse, Name und Kürzel des Fachs und das Tripel des
Lehrauftrags. Ein Kürzel oder Name eines stillgelegten Datensatzes ist wieder vergebbar. Die Regel
steht als Datenbank-Constraint; eine Verletzung zeigt sich als fachliche Dublette-Meldung.

### Stammdatenpflege

Die Oberfläche, mit der der Organizer Lehrkräfte, Klassen, Fächer und Lehraufträge anlegt, ändert,
stilllegt und reaktiviert. Lehraufträge erteilt er aus Sicht der Lehrkraft in Masse und prüft sie
in einer filterbaren Gesamtliste. Sie ist ein Eingangsadapter dieses Kontexts.

### Schuljahreswechsel

Kein eigener Vorgang im Produkt: Die Klassen bleiben bestehen, die Lehraufträge werden per
Mehrfachauswahl stillgelegt und neu erteilt. Vergangene Sprechtage bleiben unverändert lesbar.

### Schnittstelle

Ein möglicher späterer Weg, auf dem Stammdaten aus einem Vorsystem der Schule (Schulverwaltung,
Stundenplan) hierher gelangen. **Sie ist nicht gebaut**; sie wäre ein zweiter Eingangsadapter am
Port `MaintainStammdaten`. Offen: Wiedererkennung über eine Fremd-Id, der Umgang mit Datensätzen,
die im nächsten Export fehlen, und ein **führendes System** (Schreibschutz importierter Felder).
Das wird entschieden, wenn Vorsystem und Format bekannt sind.

## Begriffe, die wir nicht benutzen

| Nicht                       | Sondern                                                          |
|-----------------------------|------------------------------------------------------------------|
| Lehrer                      | **Lehrkraft** (nur der Spalten-/Tabellenname bleibt `lehrer`)     |
| Löschen (von Stammdaten)    | **Stilllegen** — gelöscht wird hier nichts                        |
| Lehrauftrag ändern          | alten **stilllegen**, neuen **erteilen**                          |
| Kurs, Unterricht            | **Lehrauftrag**                                                   |
