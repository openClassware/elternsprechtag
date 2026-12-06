# ADR 0009: Die Stammdatenpflege ist ein Eingangsadapter der Schulorganisation

Status: akzeptiert
Datum: 2026-12-06

Ergänzt [ADR 0003](0003-hexagonale-architektur-mit-zwei-kontexten.md): Dort steht, die
Schulorganisation habe keinen Web-Adapter. Diese ADR nimmt das zurück, begründet es und legt fest,
wie die beiden Oberflächen nebeneinander leben.

## Kontext

Lehrkräfte, Klassen, Fächer und Lehraufträge entstehen heute nur per SQL oder aus den Demo-Daten.
Ohne Lehraufträge erzeugt ein veröffentlichter Sprechtag keine Termine; die Schul-IT müsste zu jedem
Schuljahr und bei jeder Korrektur SQL schreiben. Eine Schnittstelle zu einem Vorsystem der Schule
wäre der bessere Weg, aber weder ein Vorsystem noch ein Format sind bekannt. Für die Version 1.0
braucht es deshalb einen eigenen Weg zur Pflege — der so geschnitten ist, dass eine Schnittstelle
später daneben andocken kann, ohne dass die Regeln der Stammdaten neu verhandelt werden.

ADR 0003 schloss einen Web-Adapter der Schulorganisation aus, damit nicht zwei Eingangstüren
dieselbe Frage beantworten. Diese Begründung trägt nur, solange die Schulorganisation nichts
Eigenes zu fragen hat. Pflegen ist aber ihre eigene Frage, nicht die des Sprechtags.

## Entscheidung

**Die Stammdatenpflege ist ein Eingangsadapter der Schulorganisation** (`schulorganisation/adapter/in/web`).
Er ruft ausschließlich deren Use-Case-Ports, allen voran `MaintainStammdaten`. Eine spätere
Schnittstelle zu einem Vorsystem wird ein **zweiter, gleichrangiger Eingangsadapter** am selben
Port — kein Sonderweg.

- Der Sprechtag liest Stammdaten weiterhin nur über `Stammdaten` und schreibt nie.
- Ein Web-Adapter der Schulorganisation importiert **nichts aus dem Sprechtag-Kontext**; die
  Kontextgrenze bleibt einseitig. Die übrigen Grenzregeln gelten unverändert.
- **Geteilte Oberfläche.** `MainLayout`, `PageLayout` samt Presenter und `LegalLinks` ziehen nach
  `de.openclassware.elternsprechtag.layout`, die Datums-/Zeit-Formatierung `Formats` nach
  `…elternsprechtag.format` — beide Pakete stehen außerhalb der Kontexte und importieren keinen von
  beiden. Die Versionszeile im Footer holt das Layout über seinen eigenen Port `VersionSource`,
  den `config` an `ViewVersion` anschließt. Der `ArchitectureTest` prüft das.
- **Lebenszyklus aktiv ⇄ stillgelegt.** Neu ist der Weg zurück: **Reaktivieren** bringt einen
  stillgelegten Datensatz mit derselben Identität zurück. Stilllegen kaskadiert nicht; ein
  Lehrauftrag ist **verdeckt**, sobald Lehrkraft, Klasse oder Fach stillgelegt sind.
- **Eindeutigkeit** gilt unter den aktiven Datensätzen, ohne Rücksicht auf Groß- und
  Kleinschreibung (Kürzel der Lehrkraft, Klassenname, Fachname, Fach-Kürzel, Lehrauftrags-Tripel).
  Sie bleibt Datenbank-Constraint; der Persistenz-Adapter übersetzt die Verletzung in eine
  fachliche Exception.
- Gelöscht wird weiterhin nichts. Stilllegen im laufenden Sprechtag lässt Buchungen gültig (ihr
  Ziel ist eingefroren), nimmt freie Termine aus dem Angebot und storniert nichts von selbst.

## Folgen

- Der Kontext hat eine Oberfläche; „ohne in/web" fällt aus `CLAUDE.md`, `ARCHITECTURE.md` und dem
  `ArchitectureTest`. „reaktivieren" wird Glossarverb (ADR 0008).
- Zwei Web-Adapter teilen sich Layout und Formatierung, kennen einander aber nicht.
- Nicht Teil dieser Entscheidung: jede Schnittstelle zu einem Vorsystem (Fremd-Id, Umgang mit
  fehlenden Datensätzen) und ein führendes System.
