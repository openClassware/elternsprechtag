---
title: Glossar
description: Die Begriffe der Anwendung in Anwendersprache, mit dem Fachbegriff daneben, wo er anders lautet.
sidebar:
  order: 1
---
Die Begriffe, die in der Anwendung und auf dieser Site vorkommen, alphabetisch. Wo die Site ein
deutsches Wort für einen englischen Fachbegriff benutzt, stehen beide Formen da — den Fachbegriff
finden Sie in Fehlermeldungen, im Quellcode und in den Unterlagen für Entwickler.

**Abgeschlossen** — Status eines Sprechtags, der vorbei ist. Die Anwendung setzt ihn selbst, in der
Nacht nach dem Sprechtag; von Hand lässt er sich nicht wählen. Siehe [Zustände von Sprechtag und
Termin](/referenz/zustaende-von-sprechtag-und-termin/).

**Absagen** — Einen ganzen Sprechtag streichen. Alle Familien mit Termin bekommen eine E-Mail, der
Status wird *Abgesagt*, und das lässt sich nicht zurücknehmen. Abgesagt wird ein Sprechtag, nicht
eine Buchung — eine einzelne Buchung wird *storniert*. Siehe [Einen Sprechtag
absagen](/anwendungsfaelle/einen-sprechtag-absagen/).

**Aktiv** — Status eines veröffentlichten Sprechtags. Eltern können über den Zugangs-Link buchen,
bis der Anmeldeschluss erreicht ist.

**Angaben entfernen** — Die Namen von Eltern und Kind und die E-Mail-Adresse einer Buchung durch
Platzhalter ersetzen und die Notiz löschen, weil die Familie es verlangt. Termin, Klasse und Fach
bleiben stehen. Dasselbe macht die Anwendung von selbst mit allen Buchungen, wenn die
Aufbewahrungsfrist abläuft. Siehe [Einem Löschverlangen
nachkommen](/anwendungsfaelle/einem-loeschverlangen-nachkommen/).

**Anmeldefrist** — Wie viele Tage vor dem Sprechtag die Anmeldung über den Zugangs-Link schließt.
Sie tragen sie beim Sprechtag ein, erlaubt sind 0 bis 28 Tage. Bei 0 können Eltern bis zum Beginn
des Sprechtags buchen.

**Anmeldeschluss** — Der Zeitpunkt, der aus der Anmeldefrist folgt: das Ende des Tages so viele Tage
vor dem Sprechtag („Anmeldung bis einschließlich 20. Oktober“), bei einer Frist von 0 Tagen der
Beginn des Sprechtags. Danach zeigt der Zugangs-Link *Die Anmeldung ist beendet*. Sie selbst können
weiter nachtragen. Siehe [Die Anmeldung verlängern oder wieder
öffnen](/anwendungsfaelle/die-anmeldung-verlaengern-oder-wieder-oeffnen/).

**Aufbewahrungsfrist** — Wie lange die Angaben der Familien nach dem Ende eines Sprechtags
gespeichert bleiben, üblicherweise 30 Tage. Danach ersetzt die Anwendung sie in der Nacht durch
Platzhalter. Die Schul-IT stellt die Frist ein; im Formular des Sprechtags gibt es sie nicht. Siehe
[Wann personenbezogene Angaben entfernt werden](/datenschutz/wann-personenbezogene-angaben-entfernt-werden/).

**Ausfall** — Eine Lehrkraft kann einzelne oder alle ihre Termine nicht wahrnehmen. Diese Termine
*entfallen*, Buchungen darauf werden storniert, und die Familien bekommen eine E-Mail. Siehe [Eine
Lehrkraft fällt aus](/anwendungsfaelle/eine-lehrkraft-faellt-aus/).

**Auswertung** — Ihre Sicht auf einen Sprechtag: je Lehrkraft der Plan mit allen Buchungen. Von hier
aus tragen Sie nach, buchen um, stornieren und drucken die Tagespläne. Siehe [Die Buchungen eines
Sprechtags einsehen](/anwendungsfaelle/die-buchungen-eines-sprechtags-einsehen/).

**Buchung** — Ein Termin, den eine Familie für ihr Kind bei einer Lehrkraft gewählt hat. Sie hält
fest, wer gebucht hat, für welches Kind, bei wem, in welchem Fach und mit welcher Notiz. Eine
Buchung ist *zugesagt*, bis sie storniert wird.

**Elternsprechtag** — Der Name der Anwendung und der Seite, die Eltern über den Zugangs-Link sehen.
Gemeint ist dasselbe wie mit *Sprechtag*.

**Entfallen** — Ein Termin, für den die Lehrkraft nicht bereitsteht, weil sie ausfällt. Er wird
Eltern nicht mehr angeboten und lässt sich nicht wieder freigeben.

**Entwurf** — Status eines Sprechtags, der noch vorbereitet wird. Eltern sehen über den Zugangs-Link
nur *Nicht verfügbar*, Termine gibt es noch keine. Nur ein Entwurf lässt sich löschen.

**Erinnerung** — Eine E-Mail an jede Familie mit Termin, ein bis drei Tage vor dem Sprechtag. Wie
viele Tage vorher, tragen Sie beim Sprechtag ein; 0 heißt: keine Erinnerung. Siehe [Welche E-Mails
Eltern bekommen](/referenz/welche-e-mails-eltern-bekommen/).

**Fach** — Das Unterrichtsfach, über das gesprochen wird. Eltern sehen es unter dem Namen der
Lehrkraft.

**Familie** — Wer bucht und für wen: der Name eines Elternteils, der Name des Kindes und die
E-Mail-Adresse. Ein Konto haben Familien nicht — die Angaben stehen an jeder einzelnen Buchung.

**Klasse** — Eine Schulklasse wie die 5a. Ein Sprechtag lädt eine oder mehrere Klassen ein; daraus
ergibt sich, welche Lehrkräfte teilnehmen.

**Lehrauftrag** — Wer was in welcher Klasse unterrichtet: „Frau Krause unterrichtet Deutsch in der
5a“. Eltern buchen eine Lehrkraft in einem Fach, also einen Lehrauftrag. Lehraufträge sind
Stammdaten, die die Schul-IT anlegt (Erstbefüllung per SQL).

**Lehrkraft** — Die Person, mit der am Sprechtag gesprochen wird. Lehrkräfte melden sich nicht an
der Anwendung an; ihren Plan bekommen sie als ausgedrucktes Tagesplan-Blatt.

**Nachtragen** — Sie buchen für eine Familie, die nicht selbst bucht — weil sie anruft, vor der Tür
steht oder keine E-Mail-Adresse hat. Das geht auch nach dem Anmeldeschluss, bis der Sprechtag
abgeschlossen ist. Siehe [Eine Familie nachtragen](/anwendungsfaelle/eine-familie-nachtragen/).

**Nicht erreicht** — Eine E-Mail, die der Mailserver nicht angenommen hat. Die Auswertung sammelt
solche Familien in einem eigenen Block, damit Sie sie anrufen können. Siehe [Nicht erreichte
Familien nachfassen](/anwendungsfaelle/nicht-erreichte-familien-nachfassen/).

**Notiz** — Ein kurzer Text der Familie an die Lehrkraft, etwa „Leseförderung besprechen“. Sie steht
auf dem Tagesplan-Blatt und in der Bestätigung.

**Organisator** (im Code: Organizer) — Wer die Sprechtage anlegt, veröffentlicht, auswertet und
absagt — meist das Sekretariat. Es gibt genau einen Zugang für diese Rolle.

**Personenbezogene Angaben bis …** — Der Hinweis an einem abgeschlossenen oder abgesagten Sprechtag
in der Liste: der letzte Tag, an dem die Angaben der Familien noch gespeichert sind. Danach ersetzt
die Anwendung sie durch Platzhalter, siehe *Aufbewahrungsfrist*. Ist das geschehen, nennt der
Hinweis den Tag, an dem die Angaben entfernt wurden.

**Schulkontakt** — Wie Eltern die Schule erreichen, als freier Text: Ansprechperson, Telefon,
Sprechzeiten. Er ist Pflicht und steht in jeder E-Mail an die Eltern und auf den Hinweisseiten des
Zugangs-Links.

**Slot-Länge** — Wie lange ein einzelner Termin dauert, etwa 10 oder 15 Minuten.

**Sprechtag** — Der Nachmittag, an dem Lehrkräfte für Gespräche bereitstehen: Datum, Zeitfenster,
Slot-Länge, eingeladene Klassen, Ort und Schulkontakt.

**Stellvertreteradresse** — Die E-Mail-Adresse der Schule, die Sie beim Nachtragen für eine Familie
ohne eigene Adresse eintragen. Die Mails an diese Familie landen dann im Sekretariat, das sie
weitergibt.

**Stornieren** — Eine einzelne Buchung zurücknehmen, meist weil die Familie anruft. Der Termin wird
wieder frei, eine E-Mail geht nicht hinaus. Siehe [Eine Buchung
stornieren](/anwendungsfaelle/eine-buchung-stornieren/).

**Tagesplan** — Das ausgedruckte Blatt einer Lehrkraft mit ihren Terminen des Sprechtags, freien
Slots und einer Spalte für Notizen. Siehe [Das Tagesplan-Blatt
lesen](/anwendungsfaelle/das-tagesplan-blatt-lesen/).

**Termin** — Ein Zeitabschnitt einer Lehrkraft am Sprechtag, etwa 14:20 bis 14:30 Uhr. Termine
entstehen beim Veröffentlichen, je Lehrkraft und Slot einer. Eltern sehen sie als *frei* oder
*belegt*.

**Umbuchen** — Eine bestehende Buchung auf einen anderen freien Termin derselben Lehrkraft legen.
Die Familie bekommt eine E-Mail mit dem neuen Termin. Siehe [Eine Buchung
umbuchen](/anwendungsfaelle/eine-buchung-umbuchen/).

**Veröffentlichen** — Einen Entwurf freigeben: Die Termine entstehen, der Status wird *Aktiv*, und
Eltern können über den Zugangs-Link buchen. In der Liste heißt der Schritt **Aktiv setzen**. Siehe
[Einen Sprechtag veröffentlichen](/anwendungsfaelle/einen-sprechtag-veroeffentlichen/).

**Zeitfenster** — Von wann bis wann der ganze Sprechtag geht, etwa 14:00 bis 18:00 Uhr. Nicht zu
verwechseln mit dem einzelnen Termin.

**Zugangs-Link** (im Code: Access-Token) — Der Link, über den Eltern buchen, etwa
`https://…/elternsprechtag/…`. Jeder Sprechtag hat genau einen, er gilt für alle Familien und ändert
sich nie. Wer ihn hat, kann buchen — Eltern melden sich nicht an. Siehe [Den Zugangs-Link an die
Eltern weitergeben](/anwendungsfaelle/den-zugangs-link-an-die-eltern-weitergeben/) und [Was Eltern
über den Zugangs-Link sehen](/referenz/was-eltern-ueber-den-zugangs-link-sehen/).
