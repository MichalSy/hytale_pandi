# Pandi's Railway Mod 1.0.13

Server-Mod für Hytale Release 0.8.3. Bei einer gemeinsamen Welt installiert der Host die Mod und aktiviert sie in den Welteinstellungen.

## Eine Strecke bauen

Du brauchst nur die **normale Schiene** (`Rail`). An der Werkbank unter **Tüfteln** ergeben zwei Holzbretter und ein Eisenbarren vier Schienen. Im Kreativmodus suchst du nach **Schiene**. Beim Abbauen im normalen Spielmodus erhältst du aus jeder Form wieder eine Schiene.

Setze jeweils eine Schiene auf einen festen Bodenblock. Beim Bauen und Abbauen prüft die Mod die vier direkten Nachbarfelder und den Höhenunterschied. Die Reihenfolge und die Blickrichtung beim Platzieren spielen für die Verbindung keine Rolle.

| So liegen die Gleise | Daraus entsteht |
| --- | --- |
| Einzelnes Feld ohne Anschluss | Gerade in der gesetzten Ausrichtung |
| Ein Anschluss | Prellbock am freien Ende, auch ohne Lore |
| Zwei Anschlüsse gegenüber oder über Eck | Gerade oder Kurve |
| Drei oder vier Anschlüsse auf einer Ebene | T-Weiche oder Kreuzung |
| Nächstes Feld in Fahrtrichtung einen Block höher | Rampe auf dem unteren Feld, in beide Richtungen befahrbar |

Für einen langen Anstieg baust du den Boden wie eine Treppe. Lege auf jede Stufe eine normale Schiene. Lass für eine Kurve oder eine Weiche ein ebenes Anschlussstück. Eine Rampe steigt immer gerade an. Wenn die Strecke am unteren Ende einer Rampe aufhört, sitzt der Prellbock direkt an ihrem Fuß.

![Blender-Vorschau mit zwei offenen Enden links und durchgehender Kurve rechts](art/Reconnect.png)

Links fehlt eine Schiene direkt hinter der Kurve. Beide offenen Enden haben jetzt Prellböcke. Rechts schließt eine einzige Schiene die Lücke. Die Kurve und die Gerade entstehen wieder automatisch.

## Gleise in bestehenden Welten

Beim Laden prüft die Mod auch vorhandene Gleise. Alte Steigungsschienen, T-Weichen und Prellböcke nehmen die Form an, die zu ihren Nachbarn passt. Ein alter Prellbock mitten in einer durchgehenden Strecke wird damit befahrbar. Soll der Zug dort weiter halten, lass hinter dem gewünschten Ende ein Feld frei.

Alte Sonderteile in der Schnellleiste, im Inventar und im Rucksack werden beim Betreten der Welt im Verhältnis 1 zu 1 in normale Schienen umgewandelt. Bei Entnahmen aus einer Kiste wandelt die Mod nur die entnommenen Teile im Spielerinventar um. Die alten IDs dienen dem Laden bestehender Spielstände und haben keine eigenen Rezepte mehr.

Die Mod liefert Modelle und Texturen im eigenen Paket mit. Wenn ein anderes Paket ebenfalls die Schiene `Rail` ersetzt, hängt die aktive Definition von der Ladereihenfolge ab.

## Pandis Lore

![Modell der Lore aus Blender](art/Cart.png)

[Blender-Vorschau mit zwei fahrenden Loren](art/Cart.mp4) · [Bearbeitbares 3D-Modell](art/Cart.blend)

An der Werkbank unter **Tüfteln** kostet die normale Lore zwölf Eisenbarren. Die Mod verwendet weiter den Spielgegenstand `Rail_Kart`. Bereits platzierte Loren erhalten in der aktiven Welt ebenfalls das neue Aussehen. Im normalen Modus lässt die Lore beim Abbau ihren Gegenstand fallen. Im Kreativmodus verschwindet sie wie im Grundspiel.

Der Wagen hat Eichenbretter, genietete Stahlkanten, eine Messinglaterne und seitliche Panda-Plaketten. Der obere Rand ist knapp drei Viertel eines Blocks lang. Im Innenraum liegt ein flaches Polster. Fahrer und Mitfahrer sitzen auf den angewinkelten Unterschenkeln. Im Stand kannst du dich zu einem der beiden Wagenenden drehen. Bei einem Blick zur Seite bleibt die Figur längs im Wagen sitzen. Während der Fahrt kannst du dich umschauen, ohne dich auf dem Polster umzudrehen. Die Mod spielt die [Knieposen](resources/Server/Item/Animations/PandiRailway.json) als eigene Aktion ab und beendet sie beim Aussteigen. Spielermodell und Skin bleiben erhalten.

Falls nach einer Fahrt mit Version 1.0.4 Haare oder Kleidung fehlen, nach dem Update die Welt verlassen und erneut öffnen. Hytale lädt dann das Spielermodell und den Skin gemeinsam. Eine Änderung am gespeicherten Outfit ist dafür nicht nötig.

Jede Lore behält beim Einsteigen, Ankuppeln und Richtungswechsel ihre eigene Ausrichtung. Zwei entgegengesetzt aufgestellte Wagen können gemeinsam fahren. Alle vier Räder jeder Lore rollen passend zu ihrem Wagenkasten. Ein durchgehender Stahlstreifen bildet die Lauffläche jedes Rads.

### Fahranzeige

Beim Einsteigen erscheint unten links der [Fahrhebel mit Tacho](resources/Common/UI/Custom/Hud/PandiRailway/Drive.ui). Alle Mitfahrenden sehen das Tempo des Zuges. Die Mod steuert sich über die Tastatur und schreibt keine Hinweise in den Chat.

Beim Einsteigen werden beide Hände frei und die Bauvorschau verschwindet. Solange du in der Lore sitzt, ist das Inventar gesperrt und die Schnellleiste ausgeblendet. Mausrad und Zifferntasten ändern die Auswahl nicht. Auch im Stand kannst du keine Blöcke setzen oder abbauen. Mit **F** steigst du aus und kannst mit dem vorher ausgewählten Gegenstand weiterbauen.

- Der rote Knauf bewegt sich beim Vorwärtsfahren nach oben und beim Rückwärtsfahren nach unten. Beim Ausrollen nähert er sich mit sinkendem Tempo der Mitte. Beim Bremsen bleibt er bis zum Stillstand auf derselben Seite.
- Der Tacho zeigt ganze km/h an. Ein Block zählt als ein Meter. Fünf Blöcke pro Sekunde ergeben 18 km/h. Solange die Lore rollt, zeigt der Tacho mindestens 1 km/h an. Der Hebel und die Nadel bewegen sich auch zwischen den ganzzahligen Werten.
- Beim Aussteigen verschwindet die Anzeige. Andere HUDs bleiben erhalten. Die [Grafiken](art/DriveHud.md) stammen aus Imagegen.

### Blick und Geräusche während der Fahrt

Du behältst beim Einsteigen die gewählte Perspektive. In der **Außenansicht** führt Hytale die normale Schulterkamera mit deinem gewohnten Abstand, auch in Kurven und am Hang. Jeder Fahrgast kann sich mit der Maus frei umsehen.

In der **Ego-Ansicht** bleibt auf ebenen Geraden die Spielkamera aktiv. Die [Lorenkamera](src/pandi/railway/RideCamera.java) lässt den Blick in Kurven sanft nachziehen. Am Hang folgt der Blick der Steigung. Schaust du quer zur Strecke, bleibt der Horizont waagerecht. Sobald die Bewegung abgeklungen ist, übernimmt Hytale wieder.

Mit **V** wechselst du zu Fuß und in der Lore die Perspektive. Hytale 0.8.3 meldet dem Server den Tastendruck, aber keine aktuelle Kameraeinstellung. Wenn du V umbelegst, wähle für Hytales Perspektivwechsel und „Lorenansicht wechseln“ dieselbe Taste. So erkennt die Mod, in welcher Ansicht sie den Blick unterstützen soll. Ein Wechsel während der aktiven Blickhilfe gilt bis zum nächsten Wechsel oder bis zum Aussteigen.

Pro Zug gibt es eine gemeinsame Geräuschquelle. Die Lautstärke des Rollens steigt mit der Geschwindigkeit und sinkt beim Ausrollen oder Bremsen. Im Stand startet kein neuer Ton, auch wenn du am Prellbock W hältst. Kurze, überblendete Aufnahmen verhindern ein dauerhaftes Rollgeräusch. Das zuletzt gestartete Stück klingt in weniger als 0,2 Sekunden aus. Anfahren und aktives Bremsen haben eigene Geräusche. Ab 9 km/h Aufprallgeschwindigkeit erklingt am Prellbock einmalig ein Stoß an der vordersten Lore. Die Lautstärke steigt mit dem Tempo. Rangieren, Ankuppeln und das Halten von W gegen den Prellbock lösen keinen weiteren Stoß aus. Die [Aufnahmen](resources/Common/Sounds/PandiRailway) wurden mit ElevenLabs erzeugt und für die Mod gemischt.

## Zusammen fahren

Setze eine normale Lore pro Gleisfeld direkt hinter die nächste. Die Wagen kuppeln sich automatisch. Die Wagen bleiben ohne sichtbare Verbindungsstange gekoppelt. Auf der Geraden und auf durchgehenden Steigungen beträgt der Abstand von Mitte zu Mitte einen Block. An einem Knick zwischen zwei Steigungen ist der direkte Abstand kurz etwas kleiner als der Weg entlang des Gleises. In einer engen Kurve lässt die Mod den Ecken der Wagenkästen mehr Platz. Eine freie Schiene zwischen den Wagen trennt zwei Züge.

Du kannst auch vorwärts oder rückwärts auf eine stehende Lore oder ein freies Ende eines stehenden Zuges zufahren. Beim Kontakt hält dein Zug an und kuppelt die Wagen an. Du bleibst am Steuer. Drücke **W** oder **S** erneut, um mit allen Wagen weiterzufahren.

Schau im Stand entlang der Strecke und drücke **W**. Der Zug fährt in diese Richtung, auch wenn die Lore dafür rückwärts rollen muss. Solange er rollt, kannst du dich umsehen, W loslassen und erneut drücken. Die Richtung bleibt gleich. Erst nach einem vollständigen Halt legt ein neuer Druck auf W die Richtung wieder fest. Bei einem Blick genau quer zum Gleis bleibt die bisherige Richtung erhalten.

Wer zuerst einsteigt, fährt den Zug. Die Loren warten, bis der Fahrer losfährt. Auch unbesetzte Wagen fahren mit. Wenn der Fahrer aussteigt, übernimmt ein verbleibender Fahrgast. Ohne Fahrgäste bleibt der Zug stehen.

| Taste | Wirkung |
| --- | --- |
| **F** | Einsteigen oder aussteigen |
| **V** | Die eigene Ansicht in der Lore wechseln |
| **W** | Im Stand die Blickrichtung übernehmen und beschleunigen. Bei Rückwärtsfahrt zuerst bremsen. |
| **S** | Bremsen. Halte S über den Stillstand hinaus, um rückwärts zu fahren. |
| **A** oder **D** | Vor der Weiche links oder rechts wählen. Halte die Taste, bis die Zugspitze in die Weiche einfährt. |

Nach zwei Sekunden erreichst du das Höchsttempo von fünf Blöcken pro Sekunde. Wenn du W oder S loslässt, rollt der Zug bei vollem Tempo auf freier Strecke noch etwa 19 Blöcke in knapp acht Sekunden. Mit der Gegentaste bremst du aus voller Fahrt in weniger als einer Sekunde.

Ohne Richtungswahl fährt der Zug nach Möglichkeit geradeaus. Die Weiche richtet sich nach der Fahrtrichtung des Zuges. Du kannst dich dabei umsehen. Am Gleisende hält der ganze Zug. Mit der Gegentaste kannst du wieder wegfahren.

Die Mod steuert normale Loren in der aktivierten Welt. Bei fehlenden, falsch ausgerichteten oder noch nicht geladenen Schienen fährt der Zug nicht weiter.

## Privater Fahrtest ohne Spielclient

Im Stammverzeichnis des Projekts mit Python 3, Java 25 und einer lokalen Hytale-Installation für Release 0.8.3 ausführen. Die Flatpak-Installation unter `~/.var/app/com.hypixel.HytaleLauncher/data/Hytale` wird automatisch erkannt. Bei einer anderen Installation muss `HYTALE_HOME` auf das Verzeichnis zeigen, in dem `install` und `UserData` liegen. Unter `install/release/package/game/latest` müssen `Assets.zip` und `Server/HytaleServer.jar` vorhanden sein.

```sh
python3 build.py railway --headless
```

Der Befehl baut die Mod, prüft die Java-Fahrlogik und die Modellgeometrie und startet dann nacheinander zwei lokale Server. Jeder Lauf bekommt eine leere temporäre Welt und ein separates [Test-Plugin](test/smoke/Smoke.java). Beide Server binden sich ausschließlich an `127.0.0.1:0`. Das Betriebssystem wählt den lokalen Port. Der Server läuft offline, braucht keinen Spielclient und beendet sich nach dem Test. Die bestehenden Spielstände und installierten Mods bleiben unberührt.

| Test mit simulierten Fahrgästen | Geprüftes Verhalten | Protokoll im Projektordner |
| --- | --- | --- |
| `seat` | Mittiger Sitz, Kniesitz, Kamerawinkel auf einer S-Kurve sowie bergauf und bergab, Wechsel mit V je Fahrgast, Wagenorientierung, erneuter Druck auf W, Gegenbremsen und Abstand auf fünf Steigungsschienen | `dist/railway/tests/seat.log` |
| `coupling` | Mausblick und Körperdrehung im Stand und während der Fahrt, Geräusche ohne Dauerschleifen, Ausrollen, Halt und Ankuppeln an eine dritte Lore, Rückwärtsfahrt, Stillstand und Drehsinn der Räder für beide Ausrichtungen | `dist/railway/tests/coupling.log` |

Noch vor der ersten Fahrt legt der Test eine Strecke aus normalen Schienen an. Er entfernt das Stück hinter einer Kurve und prüft beide Prellböcke, die Wiederverbindung, Weiche und Kreuzung. Außerdem testet er eine Rampe über eine Abschnittsgrenze, eine Fahrt über fünf Höhenstufen, die Umwandlung alter Blöcke, die Beute beim Abbau und die Anzahl der Rezepte. Die Inventartests prüfen volle Fächer und Teilentnahmen aus Kisten.

Bei Erfolg erscheinen `Railway seat PASS` und `Railway coupling PASS`. Bei einem Fehler im jeweiligen Log nach `SMOKE` und der ersten Exception suchen. Jeder Server hat 120 Sekunden Zeit und muss `SMOKE PASS` und `Shutdown completed` melden. Erst nach beiden erfolgreichen Durchläufen ersetzt das Skript die JAR in `dist`. Für eine anschließende lokale Installation im selben Durchgang `--install` ergänzen.

Die Tests senden echte Eingabeereignisse an den Server. Jeder simulierte Fahrgast erhält einen eigenen Skin. Im Sitztest fahren zwei weitere Loren durch Kurven. Bei einer drückt der Fahrgast vor dem Einsteigen V. Auf dieser Strecke darf die Mod bis zum Aussteigen kein Kamerapaket senden. Die andere Lore fährt in der Ego-Ansicht durch eine S-Kurve. Der Test simuliert die verzögerten, interpolierten Blickwinkel, die Hytale als Passagier in einer Kurve meldet. Er misst die gesendeten Kamerawinkel und erkennt ein Überdrehen in beiden Kurven. Zwischen den Kurven und nach der zweiten Kurve muss die native Ego-Ansicht wieder aktiv sein. Der Test kontrolliert zusätzlich V im Stand und während der Fahrt. Beim Aussteigen darf nur eine aktive Kamerasteuerung eine Freigabe senden. Der Kupplungstest sendet die Blickrichtung des Passagiers und kontrolliert die Drehung der Sitzpose. Die Java-Tests prüfen Hebelposition, Tacho, Lautstärke, Ende des Rollens und die Aufprallschwelle am Prellbock. Der Test schlägt fehl, wenn sich während der Fahrt oder beim Aussteigen das Spielermodell oder der Skin ändert. Außerdem prüft er die Radstellungen, die Registrierung der Kniepose sowie die Start- und Stoppnachrichten an den eigenen Client. Der Geometrietest misst den Platz für die angewinkelten Beine mit Lederstiefeln und schweren Stiefeln am lokal installierten Spielermodell. Besonders große Ausrüstungsstücke können weiter herausragen. Die sichtbare Fußposition eines Spielers und die Darstellung im Client lassen sich nur im Spiel beurteilen. Für die Sichtprüfung im Client von Hytale 0.8.3 so vorgehen.

1. Zu Fuß mit V in die Außenansicht wechseln. Mit F einsteigen und die Schulterseite und den Abstand mit der Ansicht vor dem Einsteigen vergleichen. Im Stand die Maus zum anderen Wagenende drehen. Die Figur sollte sich mitdrehen, die Lore stehen bleiben. Zurück in der Ego-Ansicht mit W losfahren. Die Sitzposition sollte auch auf einer Rampe mittig bleiben.
2. In der Ego-Ansicht erneut einsteigen. Die Maus stillhalten und durch eine Kurve sowie über eine Kuppe fahren. Der Blick sollte sanft nachziehen, sich am Anstieg heben und am Gefälle senken. In der nächsten Kurve mit der Maus in beide Richtungen schauen. Der Zug sollte seine Richtung und die Figur ihre Sitzposition behalten.
3. Mit W beschleunigen, loslassen und mit S bremsen. Prüfen, dass Hebel und Nadel mit sinkendem Tempo zurückgehen. S über den Halt hinaus halten. Der Hebel muss in die untere Hälfte wechseln. Am Prellbock S gedrückt halten. Bei schnellem Aufprall muss genau ein Stoß zu hören sein. Das Rollen sollte beim Ausrollen langsamer werden und beim Halt aufhören. Mit einer zweiten Lore wiederholen und prüfen, dass sich die Lautstärke nicht verdoppelt.
4. Mit F aussteigen. Eine Schiene in Slot 2 auswählen und mit F wieder einsteigen. Die Schnellleiste muss verschwinden. Im Stand und während der Fahrt über Zifferntasten und Mausrad zwischen belegten und leeren Slots wechseln und Tab drücken. Die Beine müssen in der Lore und der Körper längs ausgerichtet bleiben. Das Inventar muss geschlossen bleiben. Einen Platzierungsversuch auf freiem Boden prüfen. Nach dem Aussteigen müssen die Instrumente verschwinden, Slot 2 unverändert aktiv sein und Tab das Inventar öffnen. Die Figur muss das gleiche Outfit behalten und normal laufen. Ein zweiter Spieler kann während der Fahrt den Kniesitz und die goldenen Radmarkierungen von außen überprüfen.
5. Im neuesten `UserData/Logs/*_client.log` nach `No animation with id PandiRailKneel` suchen. Diese Meldung bedeutet, dass der Client die Pose nicht auflösen konnte, selbst wenn der Server alle Tests besteht.

### Spieltest mit Kiko unter Linux

Die sichtbare Sitzhöhe und kurze Gegenbewegungen der Kamera brauchen einen Test im Hytale-Client. Den angemeldeten Client vom Launcher verwenden. Ein separat gestarteter Offline-Client braucht eine Anmeldung des Launchers. Die aktive Welt im Spielmenü speichern und verlassen, bevor man sie für Tests kopiert. Das Original beim Test geschlossen lassen.

Für den lokalen Testplatz liegt der Kiko-Helfer unter `~/.local/share/hytale_pandi/rail-kiko`, der Quellcode daneben in `kiko-src`. Der Helfer stammt aus Kikos Desktopwerkzeugen und wird getrennt von der Mod installiert. Bei Bedarf dort mit `cargo build --offline` bauen und `target/debug/rail-kiko` als Helfer verwenden. Auf einem anderen Testplatz kann `RAIL_KIKO` auf die passende ausführbare Datei zeigen. Der Befehl `kiko` startet die Avatar-App. Das [Testskript](../../tools/railway_client.py) verwendet direkt den Fensterhelfer mit `DISPLAY=:0`. Bei einem Fokuswechsel bricht es ab. Die Fensteraufnahme benötigt das aktive Hytale-Fenster unter X11 oder XWayland. Die Eingabe unter Wayland benötigt den ydotool-Dienst.

Für den Mausradtest hat der lokale Helfer `~/.local/share/hytale_pandi/rail-kiko-scroll` den zusätzlichen Befehl `scroll`. Der Patch liegt als `rail-kiko-scroll.patch` daneben. Das Skript wählt diesen Helfer für den Mausradtest automatisch, solange `RAIL_KIKO` nicht gesetzt ist. Mit `python tools/railway_client.py scroll 1` und `python tools/railway_client.py scroll -1` in beide Richtungen prüfen. Erst zu Fuß kontrollieren, dass die Auswahl tatsächlich wechselt. Dieselben Eingaben im Stand, während der Fahrt und nach dem Aussteigen wiederholen.

**Warum die Sperre zwei Teile hat**
[Hytales Spielmodi](https://docs.hytale.com/assets/entity/gamemode/) trennen den Zugriff auf das Inventar von den Handaktionen. `PreventInventoryAccess` sperrt das Inventar. [RideLock](src/pandi/railway/RideLock.java) hebt mit dem [für Update 8 dokumentierten Slotwert −1](https://hytale.com/news/2026/12/update-8-patch-notes) nur die Auswahl auf. Die [Interaktionen](https://docs.hytale.com/assets/item/interactions/) `SwapFrom` und `SwapTo` verwenden in der Lore eine leere Aktion. Damit kann der Client den Wechsel per Mausrad gar nicht erst starten. Die pauschale Option `OverrideAllInteractions` sperrt auch Fahrtasten in `InputActionPacketHandler`. Die Kniepose braucht `AnimationSlot.Action`, denn `ServerAction` findet das Item-Animationsset in 0.8.3 nicht. Der Servertest prüft eine volle Schnellleiste und die Wiederherstellung zuvor gesetzter Sperren und Aktionen.

Für wiederholbare Fahrten steht am lokalen Testplatz das separate Werkzeug `~/.local/share/hytale_pandi/sitzprobe/Sitzprobe.jar` mit Quellcode und Buildskript bereit. **Nur in einer frischen Wegwerfwelt verwenden.** Die Datei gehört ausschließlich in deren `mods`-Ordner. In der Testwelt `Sim:Sitzprobe` und Railway aktivieren. Beide Testbefehle setzen die Figur in eine Lore. Sie überschreiben beim Aufbau Blöcke in Y 247 bis 253 und Z 0 bis 31. Mit `/sitzprobe` entsteht in X 1 bis 17 eine Strecke durch zwei gegenläufige Kurven, über eine Rampe und bis zum Prellbock. Mit `/gerade` entsteht in X 20 bis 26 eine gerade Strecke für 28 Blöcke Fahrt. Für eine zweite Fahrt in derselben Sitzung mit F aussteigen, die Bestätigung abwarten und den gewünschten Befehl erneut ausführen. Beim Neustart eine frische Kopie verwenden, damit keine alten Loren auf dem Testgleis stehen.

In der Ego-Ansicht zu Fuß starten. Bei freigegebener Fensteraufnahme und aktivem Spiel aus dem Projektordner ausführen. `pos X Y` erwartet Pixel der unskalierten Aufnahme ab der linken oberen Fensterecke. `look DX DY` bewegt die Maus relativ. Vor jeder neuen Szene die Ausrichtung prüfen.

```bash
mkdir -p dist/railway/client
python3 tools/railway_client.py hold v 145
sleep 1
python3 tools/railway_client.py shot dist/railway/client/start.png
python3 tools/railway_client.py keys Eingabe
python3 tools/railway_client.py text '/sitzprobe'
python3 tools/railway_client.py keys Eingabe
sleep 3
python3 tools/railway_client.py look 0 165
python3 tools/railway_client.py video dist/railway/client/fahrt.mp4 --seconds 11 &
aufnahme=$!
sleep 0.6
python3 tools/railway_client.py hold w 4000
python3 tools/railway_client.py hold w 4000
wait "$aufnahme"
```

- Nach dem Aussteigen die aktive Ansicht prüfen. Für die zweite Fahrt zu Fuß in die Ego-Ansicht wechseln und ab dem ersten `keys Eingabe` mit einem anderen Dateinamen wiederholen. Die Aufnahmen sind stumm. Nach der gesamten Sequenz mit dem Video-Skill beide Kurven und die Kuppe zeitlich dichter prüfen. Für ein kleineres Video bei Bedarf mit FFmpeg die Breite auf 768 Pixel reduzieren und alle Bilder behalten.
- Für den Standtest mit V nach außen wechseln. Seitlich auf das Polster schauen, dann in die Gegenrichtung und zurück zur Seite. Die Figur muss längs sitzen und in beiden Stellungen gleich tief im Wagen bleiben. Die Kniepose lässt `Origin`, `Mount-Attachment` und `Pelvis` frei, damit das Spiel das Becken um 45 Modelleinheiten absenkt.
- Für eine Kurve die Maus ruhen lassen. In Hytale 0.8.3 enthält die gemeldete Kopfdrehung bereits die Wagendrehung. Den Wagenwinkel nur zum Erkennen der Kurve verwenden. Während des Einlenkens den geglätteten Winkel direkt übernehmen, damit die lokale Passagierkamera den Blick nicht kurz gegen die neue Richtung zieht. Neben der Endrichtung die Bewegung einer festen Kante im Hintergrund prüfen.
- Für den Vergleich auf ebener Strecke mit `/gerade` starten. Bis zum Prellbock W halten, die Maus nach dem Ausrichten ruhen lassen. Bei beiden Ansichten darf die Mod auf einer ebenen Geraden ohne Tastendruck kein `SetServerCamera` schicken. Eine eigene Kamera am Spieler kann beim Fahren kurz relativ zur Lore zurückspringen. Die Java-Tests prüfen Strecke, Sitzposition und Blickwinkel über 150 Blockwechsel pro Richtung.
- Beide Ansichten separat prüfen. Hytale übermittelt bei der gemeinsamen Belegung von V die Aktion `Pandi_Rail_View` auch zu Fuß. [RiderPose](src/pandi/railway/RiderPose.java) merkt sich den Wechsel pro Spieler über den Ausstieg hinaus. Den Test mit V vor dem Einstieg, auf der Geraden und beim Einlenken wiederholen. Auf der Außenfahrt durchgehend Hytales Schulterkamera verwenden. Eine eigene zentrierte Kamera verändert Bildausschnitt und Abstand. In der Ego-Ansicht nach jedem Eingriff die Kamera freigeben. Im Stand liefert `HeadRotation` die Blickrichtung für den Start.
- Die Aufnahme mit 30 Bildern pro Sekunde kann einzelne Bilder überspringen oder wiederholen. Auf festen Boden neben dem Gleis achten und denselben Abschnitt mehrmals prüfen. Zur Diagnose mit der Serverposition, der vom Tracker übermittelten Position und dem Weg aus Geschwindigkeit und Tickdauer vergleichen.
- Bei einem einzelnen Rücksprung mit versetzten Farbflächen die Fahrt mit einer zweiten Aufnahme vergleichen. Am lokalen Testplatz liest `RAIL_KIKO="$HOME/.local/share/hytale_pandi/rail-kiko-x11" python3 tools/railway_client.py video dist/railway/client/vergleich.mp4 --seconds 11` das aktive Hytale-Fenster direkt über X11 mit 15 Bildern pro Sekunde aus. Der zugehörige Patch `rail-kiko-x11.patch` liegt neben dem Helfer. In einer Kopie von `kiko-src` mit `patch -p1` anwenden und mit `cargo build --offline` bauen. Bei halber Bildrate können sehr kurze Sprünge unentdeckt bleiben.

### Springen auf einer Geraden messen

In der Testwelt zu Fuß die Außenansicht wählen und `/gerade` ausführen. Am lokalen Testplatz mit `python3 tools/railway_client.py look 0 165` die Kamera leicht senken. Vor dem Anfahren die Kamera zur Ruhe kommen lassen. Acht Sekunden bei festem Blick bis zum Prellbock aufzeichnen. Zuerst die gesamte Fahrt und dann die auffälligen Stellen mit dem Video-Skill ansehen. Ergänzend misst das [Prüfskript](../../tools/railway_stability.py) mit Python ab 3.10 und OpenCV die Lage der Wagenrückwand gegenüber dem ersten Bild.

```sh
python3 tools/railway_stability.py dist/railway/client/Gerade.mp4
```

Bei der lokalen Schulterkamera liegt die Mitte der Rückwand bei 45,6 Prozent der Bildbreite. Der Ausschnitt beginnt bei 81,6 Prozent der Bildhöhe. Bei anderen Einstellungen mit `--center` und `--top` die Position als Bruchteil der Breite und Höhe angeben. Für die gegenüberliegende Schulter zum Beispiel `--center 0.544` verwenden. Der Ausschnitt muss über der Schnellleiste liegen und die Rückwand erfassen. Die Messung gilt nur bei festem Blick auf ebenem Gleis. Sie erfasst die Position des Wagens im Bild. Ausgelassene Bilder oder Schwankungen der Bildrate lassen sich damit nicht feststellen.

## Bauen und prüfen

Aus dem Stammordner des Repositorys mit Python 3, JDK 25 und einer lokalen Hytale-Installation ausführen. `HYTALE_HOME` kann auf den Ordner mit `install` und `UserData` gesetzt werden.

```sh
python3 build.py railway --test
python3 tools/validate.py dist/Pandi_Railway_Mod.jar --boot
python3 tools/validate.py dist/Pandi_Railway_Mod.jar
python3 build.py railway --install
```

Der Server wird nur zum Kompilieren und Prüfen verwendet. Das Paket enthält das Plugin und seine Spielinhalte. Testklassen, Blender-Dateien und der Hytale-Server bleiben außerhalb der JAR.

[Cart.blend](art/Cart.blend) enthält die Lore mit vier getrennten Radachsen. [cart.py](art/cart.py) exportiert das Modell, ein Inventarsymbol und eine 256 × 256 Pixel große UV-Karte. Darin stecken die Materialien der Gleise und vier [mit Imagegen erstellte Beschläge](art/Fittings.md). Die Radstellungen liegen unter [Wheels](resources/Common/Items/PandiRailway/Wheels). Der Server verwendet die Radgröße und die tatsächlich zurückgelegte Strecke für die Auswahl der Stellung.

Die [Blender-Datei](art/Railway.blend) enthält alle Gleisformen einschließlich beider Kurven und der Rampe mit Prellbock. Das Skript [railway.py](art/railway.py) exportiert die Blockmodelle und rendert die Vorschau. Nur in einer frischen Sitzung ausführen, da das Skript die Szene zurücksetzt. Die Texturen für [Eichenholz](art/Oak.png), [Metall und Stirnholz](art/Forge.png) und [Warnmarkierungen](art/Materials.png) stammen aus Imagegen. Die Inventarsymbole zeigen gerenderte Ansichten der Modelle.

Für den Export mit Blender 5.3 wird Shapely 2.1 für das in Blender enthaltene Python 3.13 benötigt. Ein lokaler Build kann die Bibliothek über einen separaten Ordner laden.

```sh
uv pip install --target dist/rail-libs --python-version 3.13 --only-binary :all: --no-deps shapely==2.1.2
blender -b --factory-startup --python-exit-code 1 --python mods/railway/art/railway.py -- --libraries "$PWD/dist/rail-libs"
```

Mit `--reconnect` als zusätzlichem Argument hinter dem Bibliothekspfad rendert Blender den Vergleich mit und ohne Lücke. Nach dem Gleisexport die Lore neu erzeugen. Das optionale zweite Skript rendert zwei Loren in Blender. Es zeigt Vorwärtsfahrt, Halt und Rückwärtsfahrt mit den Radstellungen aus der Mod.

```sh
blender -b --factory-startup --python-exit-code 1 --python mods/railway/art/cart.py
blender -b --factory-startup --python-exit-code 1 --python mods/railway/art/preview_cart.py
ffmpeg -framerate 24 -start_number 1 -i dist/railway/CartFrames/cart-%04d.png -c:v libx264 -pix_fmt yuv420p -crf 15 -movflags +faststart -an dist/railway/Pandi-Lore.mp4
```

## UV-Mapping

Alle Gleisformen einschließlich beider Prellböcke verwenden [eine gemeinsame Textur mit 512 × 512 Pixeln](resources/Common/Blocks/Tinkering/Rails/Rail_Texture.png). Die Gerade besteht aus drei Schwellen, sechs Halteplatten und zwei durchgehenden Stahlprofilen. Die Platten enthalten die Schraubenköpfe und deren Schatten. Für die Balken gibt es vier Oberseiten, zwei Längsseiten und eine eigene Stirnholzfläche. Die Steigungen bestehen aus geschlossenen Stahlprofilen mit bündigen Anschlüssen. Die großen Materialvorlagen bleiben außerhalb der Mod.

[railheads.py](art/railheads.py) berechnet die Längsmaserung des Stahls entlang der Fahrwege und erzeugt aus den Umrissen die senkrechten Seitenwände. Beide Kurven teilen sich eine gedrehte UV-Insel. Die Weiche hat eine eigene Lauffläche mit Aussparungen für die Spurkränze. Beim Export werden Spurweite und Farbe an den Anschlüssen mit der Geraden verglichen. [geometry.py](test/geometry.py) prüft mit `--test` die UV-Grenzen, die gemeinsame Textur und überlappende Flächen.
