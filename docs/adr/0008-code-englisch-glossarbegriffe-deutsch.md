# ADR 0008: Code auf Englisch, Glossarbegriffe bleiben deutsch

Status: akzeptiert
Datum: 2026-11-29

Löst die **Sprachkonvention** aus
[ADR 0003](0003-hexagonale-architektur-mit-zwei-kontexten.md) ab; alles andere dort gilt weiter.

## Kontext

ADR 0003 hat Fachsprache deutsch und Architekturvokabular englisch gesetzt. Dazwischen liegt das
meiste, was im Code benannt wird — Verben, Hilfstypen, Zustände der Oberfläche, Kommentare —, und
dafür sagte die Konvention nichts. Die Folge ist ein Mischmasch ohne klare Grenze: Dieselbe Sache
heißt teils zweierlei (`BookingSession` neben `Buchungsvorgang`, `CancelSprechtagDialog` neben
`Absagen`), und bei jedem neuen Namen wird neu entschieden.

## Entscheidung

**Code ist englisch. Glossarbegriffe sind deutsche Eigennamen darin** — auch in gemischten Namen wie
`activeBuchung()`.

### Was deutsch ist

- **Glossarbegriff** ist, was in einem `GLOSSARY.md` (beide Kontexte) oder in `GLOSSARY-MAP.md`
  **definiert** ist: als Überschrift, fett, als Code oder unter „Sprachgebrauch". Definiert ist nur,
  was ein Eintrag **einführt**; bloße Betonung und Verweise auf Klassen oder Methoden zählen nicht.
  Auch Fließtext zählt nicht: `datum` → `date`, `ort` → `location`, `beginn` → `start`.
  `Zeitfenster`, `Rahmen`, `Slot`, `Ausfall` und `Stammdaten` bleiben.
- **Glossarverben** bleiben deutsch: buchen, stornieren, umbuchen, nachtragen, nachbuchen, absagen,
  veröffentlichen, abschließen, stilllegen, erteilen, anonymisieren, löschen. Alle anderen Verben
  sind englisch (`change…`, `is…`, `require…`, `load`, `save`).
- Domänentypen **ohne Definition** (`Ereignis`, `Zeitraum`, `Verfuegbarkeit`, `Anlass`, `Mailart`,
  `Zustellergebnis`, `Pflichttext`, `Aggregat`) werden übersetzt, z. B. `DomainEvent`, `TimeRange`,
  `Availability`.

### Wie Namen gebildet werden

- Methoden stehen im **Infinitiv** (`stornieren`, `absagen`), Ereignisse und Zustände im
  **Partizip** (`BuchungStorniert`, `isStorniert`).
- Glossarverb **mit Objekt**: Das Objekt steht vor dem Infinitiv (`lehrkraftStilllegen`,
  `angabenEntfernen`). Ein englisches Verb steht vorn (`changeAnmeldefrist`).
- Zusammensetzungen entstehen **Wort für Wort**, ohne Fugen-s vor einem englischen Wort:
  `BuchungNotFoundException`, `BuchungRequest`, `TerminRow`. Definierte Komposita bleiben ganz
  (`Buchungsziel`). Umlaute werden `ae`/`oe`/`ue` — aber nur in **Bezeichnern**: In Kommentaren und
  Exception-Texten behalten Glossarwörter ihre Umlaute und werden normal gebeugt.
- **Deutsche Plurale**, auch als Repository-Ports: `termine.save(termin)`, nie `Termins`.
- Use-Case-Ports ohne Glossarverb sind englisch mit Objekt: `CreateSprechtag`, `EditSprechtag`,
  `PrintTagesplan`, `DuplicateSprechtag`, `ViewAuswertung`. Glossarverben stehen allein (`Umbuchen`).
- Vom Glossar **verbotene Wörter** verschwinden: `ZeitstrukturEingefrorenException` →
  `RahmenFrozenException`, `Materialisieren` → `CreateTermine`, `Elternlink` → `ZugangsLink`,
  `TerminBelegtException` → `TerminVergebenException`.
- Englische Doppelgänger von Glossarbegriffen werden deutsch: `BookingSession` →
  `BuchungsvorgangSession`, `CancelSprechtagDialog` → `SprechtagAbsagenDialog`,
  `DeleteSprechtagDialog` → `SprechtagLoeschenDialog`.

### Was englisch ist und was deutsch bleibt

- **Englisch:** Java, CSS, i18n-Schlüssel, Skripte (`tools/`, `site/`), GitHub Actions,
  Frontmatter-Schlüssel, Kommentare, Testnamen, Exception- und Logtexte sowie Kommentare in
  `.properties`-Dateien.
- **Deutsch:** Prosa (`CLAUDE.md`, `docs/`, Glossare), Issues, PRs, Commits, UI-Texte,
  Anwender-Doku, Testdaten und erwartete UI-Texte in Tests.

### Was unverändert bleibt

- **`src/main/resources/db/**`** — Schema, Migrationen V1–V12 und Demo-Seed samt Kommentaren
  (Flyway-Prüfsummen). Nur neue Migrationen folgen der neuen Regel.
- **Enum-Werte, die in der Datenbank stehen.** Der Enum-Typ wird übersetzt, es entsteht also
  `Availability.VERFUEGBAR`. Werte nicht gespeicherter Enums folgen der normalen Regel.
- **Konfigurations-Properties und Umgebungsvariablen** — und deshalb die Felder von
  `ElternsprechtagProperties`, sie binden über ihren Namen.
- **Routen, verteilte Zugangs-Links und Slugs der Doku-Site** (`site/screenshots/faelle/<slug>.mjs`
  samt Inhaltsseiten).

### Durchsetzung und Umstellung

- Die Regel steht in `CLAUDE.md`, der Rest ist Review. Ein Test (`ForbiddenWordsTest`) lehnt
  verbotene Glossarwörter in Typnamen ab; heutige Verstöße stehen dort in einer Ausnahmeliste, die
  nur kürzer wird. Einträge, deren Verbot am Zusammenhang hängt („Elternsprechtag" ist auch der
  Produktname), prüft er nicht.
- Spalten folgen in Spring Data JDBC dem Feldnamen. Jedes umbenannte Feld eines Persistenzmodells
  bekommt ein `@Column` mit dem alten Spaltennamen.
- Die Umstellung läuft in sieben Scheiben, jede mit grünem Build und ohne Verhaltensänderung. Vor
  jeder Umbenennung gibt der Maintainer eine Tabelle alt → neu frei. Jede Scheibe benennt um, was in
  ihrem Bereich deklariert ist; Aufrufer anderswo werden nur mechanisch angepasst.
- Lebende Dokumente ziehen Codenamen mit, alte ADRs nicht.

## Begründung

- **Die Sprache eines Namens sagt, wo er nachzuschlagen ist.** Deutsch heißt: steht im Glossar.
  Englisch heißt: Technik.
- **Das Glossar entscheidet, nicht der Geschmack.** „Ist das Fachsprache?" war Ermessen; „ist das
  definiert?" lässt sich nachsehen.
- **Fachbegriffe zu übersetzen wäre schlimmer als zu mischen.** Für `Lehrauftrag`, `Sprechtag` und
  den Unterschied zwischen stornieren und absagen gibt es kein englisches Wort, das die Schule
  benutzt.

## Konsequenzen

- **Positiv:** Neue Namen folgen einer Regel statt einer Einzelentscheidung; jeder Fachbegriff hat
  im Code genau einen Namen.
- **Negativ / Kosten:**
  - Gemischte Namen (`isStorniert`, `BuchungNotFoundException`) sind Absicht und lesen sich
    ungewohnt.
  - Bis die letzte Scheibe durch ist, stehen alte und neue Namen nebeneinander.
  - Wer im Glossar einen Begriff einführt oder streicht, ändert, was im Code deutsch heißt.
  - Java-Feld und Spalte heißen nach der Umstellung stellenweise verschieden.
- **Abgrenzung:** UI und Anwender-Doku bleiben deutsch. Datenbank, Konfiguration und Verhalten
  ändern sich nicht.

## Alternativen (verworfen)

- **Alles englisch, auch die Fachsprache:** trennt den Code von der Sprache der Schule und der
  Glossare.
- **Alles deutsch:** Framework und Architekturvokabular sind englisch, der Mischmasch bliebe.
- **Die Konvention aus ADR 0003 behalten:** lässt genau den Bereich offen, in dem der Mischmasch
  entstanden ist.
