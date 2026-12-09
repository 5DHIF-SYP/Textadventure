#import "../template/brand.typ": *
#import "../template/components.typ": *
#import "../template/data.typ": *

= Spielkonzept & Game Design <kap-game>

#intro(
  audience: ("Entscheider", "Content-Autoren"),
  lead: [Ein normierter Mathetest überfordert die Klasse. Die Suche nach dem Lösungsblatt führt die Spielfigur durch die Schule und deckt nach und nach einen Kult im Lehrkörper auf.],
  topics: ([Prämisse, Setting und Ton], [Figuren], [Core Loop und Mechaniken], [Schauplätze und Weltkarte], [Rätsel-Abhängigkeiten], [Sieg-, Rücksetz- und Endbedingungen], [Beispielsitzung]),
)

== Prämisse, Setting und Ton

Die Spielfigur will einen normierten Mathetest bestehen, der weit über dem Können der Klasse liegt. Dafür soll sie das Lösungsblatt stehlen. Auf dem Weg merkt sie, dass an dieser Schule etwas zutiefst nicht stimmt.

#grid(
  columns: (1fr, 1fr), column-gutter: g(3),
  [
    #subhead[Setting]
    Das Spiel spielt in einer Schule aus Räumen und Kacheln. Es gibt keine sichtbare Karte. Die Welt entsteht über Text, ASCII-Darstellungen und gezielte Bilder einzelner Objekte (#req("E13-03"), #req("E13-04")).
  ],
  [
    #subhead[Ton und Genre]
    #pill[Horror] #pill[Supernatural] #pill[School] #pill[Detective Story]
    #v(4pt)
    Der Humor ist leicht absurd und steckt nur in Texten, nie in der Spiellogik (#req("E16-01")). Alle Inhalte sind schultauglich (#req("E16-02")).
  ],
)

Die erste Version erscheint komplett auf Englisch (#req("E13-02")). Spieltexte in dieser Dokumentation bleiben deshalb im englischen Original.

== Figuren

Acht Figuren tragen die Geschichte. Jede hat Eigenheiten im Alltag und ein verändertes Verhalten, sobald sie dem Kult angehört. Die Kürzel entsprechen den Ordnern unter `Story/Characters/`; @tab-figuren fasst sie zusammen.

#figure(
  caption: [Jede Figur verändert ihr Verhalten, sobald sie dem Kult beitritt],
  table(
    columns: (14mm, 1fr, 1fr),
    table.header[Figur][Im Alltag][Im Kult],
    [*SC*], [Gibt Aufgaben, die nützlich sein können oder nicht. Nennt sich oft „god“ und lacht danach.], [Kultführer. Will zum Gott werden und braucht dafür alle Lehrkräfte.],
    [*KU*], [Verschenkt Süßigkeiten, Computerteile und ESP32-Bauteile. Hat spontane Ideen.], [Rechte Hand von SC. Wirbt neue Mitglieder und bietet Kaffee an.],
    [*WL*], [Unterrichtet Mathematik. Gibt Aufgaben mit sehr vielen Schritten: „It's just a little task“.], [Unterrichtet nicht mehr: „I don't have time for math now“.],
    [*GU*], [Erzählt lange und sprunghaft. Versteckt wichtige Hinweise in seinen Sätzen.], [Antwortet nur noch „I can't spoiler you …“.],
    [*HU*], [Vergibt „Challenges“, die noch am selben Tag fertig sein müssen. Wirkt ahnungslos.], [Lacht nervös und weiß angeblich von nichts.],
    [*LR*], [Ruhig und freundlich, liebt das Musical „Maria Theresia“. Gibt viele Hausaufgaben.], [Gibt keine Hausaufgaben mehr.],
    [*CL*], [Vergibt kleine, leichte Aufgaben mit großzügiger Belohnung. Gibt Chemikalien heraus.], [Aufgaben werden exponentiell schwerer, nichts gibt es mehr umsonst.],
    [*Rosie*], [Betreibt die Cafeteria als Händlerin und schreibt Schulden auf. Drängt zum Kauf.], [Tritt dem Kult nicht bei.],
  ),
) <tab-figuren>

Der Wandel der Lehrkräfte ist das zentrale Indiz der Geschichte. @fig-teacher zeigt die Zustände, die das Story-Team beschreibt.

#diagram("state-teacher",
  caption: [Nach dem Beitritt ändert sich das Verhalten einer Lehrkraft dauerhaft; beim Treffen ist sie nicht ansprechbar],
  alt: "Zustandsdiagramm einer Lehrkraft: Normal, nach dem Beitritt Kultmitglied, am Treffen-Tag beim Kult-Treffen und nach etwa 30 Minuten wieder Kultmitglied.") <fig-teacher>

#subhead[Indizien]
- Lehrkräfte verhalten sich merkwürdig. KU und SC benutzen beim Manipulieren bestimmte Schlüsselwörter.
- Auf der Tafel einer Klasse verschwinden Kreuze oder werden durch ein Symbol ersetzt, sobald die Klassenvorständin oder der Klassenvorstand konvertiert ist.
- Seltsame Symbole erscheinen an Wänden, an Bürotüren und an Ausgängen.
- Religiöse Gegenstände erzeugen eine angespannte Stimmung, wenn ein Kultmitglied im Raum ist.
- Kult-Lehrkräfte treffen sich an einem bestimmten Tag etwa 30 Minuten in einem verschlossenen, jedes Mal anderen Klassenraum. Durch das Glas der Tür sieht man, wer teilnimmt.

== Core Loop und Mechaniken

Jeder Spielzug folgt demselben Kreislauf. Die Spielfigur erkundet die Schule, untersucht Objekte und Figuren, kombiniert Gegenstände und Wissen und kommt so in der Questline voran (@fig-loop).

#let loop-step(n, title, body) = block(
  width: 100%, height: 21mm, inset: g(1.5), radius: 4pt, stroke: 0.6pt + hairline, fill: white,
)[
  #text(font: font-mono, size: 8pt, fill: accent, weight: 700)[0#n]
  #v(-4pt)
  #text(weight: 700, size: 10pt, title)
  #v(-4pt)
  #text(size: 8.5pt, fill: slate, body)
]
#figure(
  kind: image, supplement: [Abb.],
  caption: [Der Core Loop verbindet die Grundbefehle mit dem Fortschritt in der Geschichte],
  grid(
    columns: (1fr, auto, 1fr, auto, 1fr, auto, 1fr), column-gutter: 6pt, align: horizon,
    loop-step(1, [Erkunden], [Gehen und umsehen]),
    text(fill: accent-fill, size: 14pt)[→],
    loop-step(2, [Untersuchen], [Objekte ansehen, mit Figuren reden]),
    text(fill: accent-fill, size: 14pt)[→],
    loop-step(3, [Kombinieren], [Items verbinden und benutzen]),
    text(fill: accent-fill, size: 14pt)[→],
    loop-step(4, [Fortschritt], [Ziel erfüllt, neuer Zugang]),
  ),
) <fig-loop>

#subhead[Mechaniken laut Story-Konzept]
#table(
  columns: (36mm, 1fr),
  table.header[Mechanik][Regel],
  [Tag und Nacht], [Die Welt hat einen Tag-Nacht-Wechsel nach der Spielzeit.],
  [Gehen], [Bewegung erfolgt kachelweise in vier Richtungen (#req("E02-02"), #req("E02-03")).],
  [Kombinieren], [Items lassen sich mit Items oder Objekten kombinieren, etwa Batterie und Taschenlampe (#req("E05-06")).],
  [Keine Karte], [Die Eingangshalle dient als Lobby. Dort helfen eine Katze und eine Karte bei der Orientierung.],
  [Pflichtunterricht], [Mathematikstunden müssen besucht werden. Wer zu spät kommt, wird „zoned“ und verliert zusätzlich etwa eine Stunde.],
  [Rücksetzen], [Ein Reset kostet eine Stunde Spielzeit und 10 % der Sticker.],
  [Währung], [Dixi-Sticker (DS) entsprechen Euro, Lumbus-Sticker (LS) Cent. 10 LS lassen sich zu 1 DS kombinieren.],
  [Münzen], [Münzen liegen in der Schule verteilt und erscheinen regelmäßig an der Kaffeemaschine. Rosie tauscht sie gegen DS und LS.],
)

#warning(title: [Rosie's Cafeteria])[Rosie verlangt eine „Sticker-Steuer“ von 20 % auf den angeschriebenen Preis. Wer anschreiben lässt, zahlt nach drei Tagen täglich 10 % Zinsen. Nach einer Woche taucht Rosie in Abständen auf und setzt die Spielfigur in die Eingangshalle zurück, außer die Rechnung wird bezahlt.]

#note[Währung und Shop gehören laut Anforderungsliste zu einem späteren Release (#req("E18-02"), #req("E18-03")). @kap-roadmap beschreibt, wie die Questline davon abhängt.]

== Schauplätze und Weltkarte

Die erste Questline spielt an sechs Schauplätzen. @fig-places zeigt sie mit ihren Zugangsbedingungen. Gesperrte Schauplätze sind gelb hervorgehoben.

#diagram("world-locations", width: 100%,
  caption: [Zwei Schauplätze sind gesperrt; der Zugang ist Teil der Rätselkette],
  alt: "Sechs Schauplätze: Eingangshalle, Mathe-Klasse, Lehrerzimmer (gesperrt, Schloss manipulieren), Bunker (gesperrt, Schlüssel von LR), Rosie's Cafeteria und Kaffeemaschine.") <fig-places>

#grid(columns: (1fr, 1.15fr), column-gutter: g(3), align: horizon,
  [
    Die Kachelwelt beschreibt `rooms.yaml`. Ein Generator erzeugt @fig-tiles bei jedem Build direkt aus dieser Datei; neue Räume erscheinen damit automatisch in der Karte.

    Die Startkachel aus `world.yaml` ist hervorgehoben. Symbole kennzeichnen Objekte (■), Items (◆) und NPCs (●).
  ],
  [#diagram("world-tiles", width: 100%, placement: none,
    caption: [Die Kachelwelt wird direkt aus `rooms.yaml` erzeugt; hier der Startbereich],
    alt: "Raum Main Hall mit zwei Kacheln. Startkachel main-hall-0-0 mit Blackboard, Flashlight und The Teacher. Ausgang EAST zur Kachel main-hall-1-0 mit Chalk.") <fig-tiles>],
)

== Rätsel-Abhängigkeiten

Die erste Questline hat ein klares Ziel: das Lösungsblatt aus dem Lehrerzimmer. Die Kette besteht aus Wissen, Gegenständen und Zugängen. @fig-puzzle-a und @fig-puzzle-b zeigen die beiden Teile der Kette.

#let legend-item(shape, label) = box[#shape #h(3pt) #text(size: 8pt, fill: slate, label)]
#let sw(fill, stroke, r: 2pt) = box(width: 14pt, height: 9pt, radius: r, fill: fill, stroke: stroke, baseline: 1pt)
#let legend = align(center, block(inset: (y: 4pt))[
  #legend-item(sw(white, 0.8pt + muted), [Schritt]) #h(10pt)
  #legend-item(sw(surface, 0.8pt + slate, r: 0pt), [Wissen (Sechseck)]) #h(10pt)
  #legend-item(sw(white, 0.8pt + slate, r: 0pt), [Gegenstand (Parallelogramm)]) #h(10pt)
  #legend-item(sw(accent-tint, 1pt + accent), [Meilenstein]) #h(10pt)
  #legend-item(sw(status.warning.tint, 1pt + status.warning.bar), [Hindernis])
])

#place(auto, float: true, clearance: g(3), block(width: 100%)[
#legend
#grid(
  columns: (1fr, 1.25fr), column-gutter: g(2),
  [#diagram("puzzle-a", width: 100%, placement: none,
    caption: [Hinweise führen zum Lehrerzimmer, doch das Blatt liegt zu hoch],
    alt: "Rätselkette Teil 1: WL kündigt den Test an, SC erwähnt das Lösungsblatt, Flaschendrehen bestimmt die Spielfigur, Hinweise sammeln, Lehrerzimmer identifiziert, Schloss manipulieren, Lösungsblatt unerreichbar auf dem Regal.") <fig-puzzle-a>],
  [#diagram("puzzle-b", width: 100%, placement: none,
    caption: [Erst der Bunkerschlüssel von LR macht die Leiter erreichbar],
    alt: "Rätselkette Teil 2: GU erwähnt die Leiter im Bunker, HU verrät, dass LR den Schlüssel hat. Mit Musical-Tickets von Rosie und einer Ausrede leiht LR den Schlüssel. Die Leiter wird repariert, das Lösungsblatt geholt und der Schlüssel zurückgegeben.") <fig-puzzle-b>],
)
])

Die Reparatur der Leiter führt das Kombinationssystem ein und dient als halbes Tutorial. In einer Ecke des Bunkers liegt außerdem der erste offene Hinweis, dass an der Schule etwas nicht stimmt.

== Sieg-, Rücksetz- und Endbedingungen

#table(
  columns: (36mm, 1fr),
  table.header[Bedingung][Auslöser und Folge],
  [Questline abgeschlossen], [Die Spielfigur gibt den Bunkerschlüssel an LR zurück. Das Gespräch liefert weitere, unheimliche Details zum Fund im Bunker.],
  [Erwischt], [Wer im Lehrerzimmer erwischt wird, wird zurückgesetzt.],
  [Unterricht verpasst], [Wer nicht pünktlich in der Mathestunde ist, wird „zoned“ und verliert zusätzlich etwa eine Stunde.],
  [Schulden], [Unbezahlte Schulden bei Rosie führen zu wiederholtem Zurücksetzen in die Eingangshalle. Die Abstände werden mit jedem Mal kürzer.],
  [Reset allgemein], [Kostet eine Stunde Spielzeit und 10 % der DS und LS.],
)

Die Story-Notizen sehen keinen endgültigen Spielverlust vor. Fehler kosten Zeit und Sticker, die Welt bleibt bestehen. Die Geschichte ist in Kapitel gegliedert; dieses Dokument beschreibt Kapitel 1.

== Beispielsitzung

@tr-start zeigt den Einstieg in die erste Questline. Die Ereignisse und Zitate stammen aus den Story-Notizen und Figurenbeschreibungen. Kursive Zeilen fassen Ereignisse zusammen.

#transcript(caption: [Einstieg in Kapitel 1: Auftrag und erste Hinweise], (
  "> look",
  "You are in the math classroom.",
  "You can see: Blackboard, WL, SC",
  "> talk to WL",
  "WL: There is a normed math test coming up. I have no control over it.",
  "SC: There is an answer key to it, you know.",
  "# The class spins a bottle. It points at you.",
  "> talk to GU",
  "GU talks about many things at once. Somewhere in between, he mentions a ladder in the bunker.",
  "> talk to HU",
  "HU: LR has the key to the bunker.",
  "> look at blackboard",
  "# A cross on the blackboard has been replaced by a strange symbol.",
)) <tr-start>

#summary(
  [Detektivgeschichte mit leisem Horror: Die Suche nach dem Lösungsblatt deckt einen Kult auf.],
  [Acht Figuren mit Alltags- und Kultverhalten liefern Hinweise und Hindernisse.],
  [Core Loop: Erkunden, Untersuchen, Kombinieren, Fortschritt.],
  [Die erste Questline verknüpft Wissen, Gegenstände und zwei gesperrte Schauplätze.],
  [Fehler kosten Zeit und Sticker; die Welt bleibt bestehen.],
)
