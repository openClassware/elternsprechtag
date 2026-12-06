# Context Map — Elternsprechtag

Das Projekt hat **zwei fachliche Kontexte**. Diese Datei sagt, welche es gibt, wo sie liegen und
wie sie zueinander stehen. Das Vokabular selbst steht je Kontext in dessen `GLOSSARY.md`.

Wer hier landet, weil er einen Begriff sucht: Er steht in genau einem der beiden Glossare — und
welches, entscheidet die Frage „wer besitzt diesen Begriff", nicht „wo wird er angezeigt".

## Die beiden Kontexte

| Kontext              | Glossar                                                                  | Code                                                    |
|----------------------|--------------------------------------------------------------------------|---------------------------------------------------------|
| **Sprechtag**        | [`docs/contexts/sprechtag/GLOSSARY.md`](docs/contexts/sprechtag/GLOSSARY.md)               | `…/elternsprechtag/sprechtag/`         |
| **Schulorganisation**| [`docs/contexts/schulorganisation/GLOSSARY.md`](docs/contexts/schulorganisation/GLOSSARY.md) | `…/elternsprechtag/schulorganisation/` |

**Sprechtag** ist der Kontext des Ablaufs: Ein Sprechtag wird angelegt, veröffentlicht, Eltern
buchen Termine, der Organizer wertet aus. Die Oberfläche des Ablaufs gehört hierher.

**Schulorganisation** ist der Kontext der Stammdaten: Lehrkräfte, Klassen, Fächer und die
Lehraufträge, die sie verbinden. Er hat mit der **Stammdatenpflege** eine eigene Oberfläche
([ADR 0009](docs/adr/0009-stammdatenpflege-als-eingangsadapter-der-schulorganisation.md)); eine
spätere Schnittstelle zu einem Vorsystem wäre ein zweiter Eingang daneben.

## Wie sie zueinander stehen

```
  ┌──────────────────┐                          ┌──────────────────────┐
  │    Sprechtag     │ ──── liest, nie ────────▶│  Schulorganisation   │
  │                  │      schreibt            │                      │
  │  Oberfläche      │      über deren          │  Stammdatenpflege    │
  │  Buchen          │      port/in             │  (eigene Oberfläche) │
  │  Auswerten       │                          │                      │
  └──────────────────┘                          └──────────────────────┘
```

Die Abhängigkeit ist **einseitig**: Der Sprechtag liest Stammdaten, die Schulorganisation weiß von
Sprechtagen nichts. Wer das umdrehen wollte, müsste erst erklären, warum eine Klasse wissen sollte,
an welchen Sprechtagen sie teilnimmt.

Drei Regeln halten die Grenze — alle drei stehen als ArchUnit-Test im Build (`ArchitectureTest`),
nicht nur hier:

1. **Nur über `port/in`.** Der Sprechtag ruft die Use-Case-Ports der Schulorganisation. Ihre
   Aggregate, Ports out, Services und Persistenzmodelle sind für ihn unsichtbar.
2. **Kein SQL joint über die Grenze.** Read-Modelle, die beide Seiten brauchen, holen ihre Teile
   aus zwei Ports und werden in Java zusammengefügt.
3. **Keine geteilten Typen.** Beide Kontexte haben ihre eigene `KlasseId`, ihren eigenen
   `Lehrauftrag`. Über die Grenze gehen nackte `UUID`s und Text — ein geteilter Typ wäre eine
   geteilte Abhängigkeit.

Die dritte Regel kostet Tipparbeit und ist der Punkt, an dem die Trennung sonst als Erstes
aufweicht. Der Gewinn steht in [ADR 0003](docs/adr/0003-hexagonale-architektur-mit-zwei-kontexten.md).

## Was die Grenze trägt

Eine **Buchung friert ihr Ziel ein**: Lehrkraft, Klasse und Fach stehen an der Buchung mit dem
Stand vom Buchungszeitpunkt, nicht als Verweis. Deshalb darf die Schulorganisation ihre Stammdaten
verändern und stilllegen, ohne dass eine vergangene Auswertung unlesbar wird — und genau das ist
die Voraussetzung dafür, dass ein Import hier überhaupt Datensätze entfernen darf.

## Wo die Entscheidungen stehen

Architektur- und Grundsatzentscheidungen liegen gemeinsam in [`docs/adr/`](docs/adr/) — beide
Kontexte sind aus derselben Codebasis geschnitten, und eine Aufteilung nach Kontext würde die
Entscheidungen zerreißen, die genau über die Grenze hinweg getroffen wurden (ADR 0003, 0004, 0005).

Architekturregeln im Ganzen: [`docs/arc/ARCHITECTURE.md`](docs/arc/ARCHITECTURE.md), Kurzfassung in
[`CLAUDE.md`](CLAUDE.md).
