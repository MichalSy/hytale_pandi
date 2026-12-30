# Pandi's Railway Mod 1.0.5

Server-Mod für Hytale Release 0.8.3. Sie steuert normale Loren auf vorhandenen Schienen und ergänzt drei Bauteile. Bei einer gemeinsamen Welt installiert der Host die Mod und aktiviert sie in den Welteinstellungen.

## Gleise in bestehenden Welten

Gerade, Links- und Rechtskurven, Kreuzungen, Steigungen und T-Weichen erhalten auch auf bestehenden Strecken die neuen Modelle. Die Block-IDs, Anschlüsse und Rezepte der normalen Schienen bleiben erhalten. Die T-Weiche hat drei Anschlüsse mit jeweils zwei Schienen und offenen Rillen für die Spurkränze. Vier getrennte Eichenbalken tragen die Weiche. Der Fahrweg bleibt frei von Hebeln.

Die Mod liefert die Modelle und Texturen unter den üblichen Hytale-Pfaden mit. Die Installation des Spiels bleibt unverändert. Wenn ein anderes Paket dieselben Schienen ersetzt, hängt das sichtbare Modell von der Ladereihenfolge ab.

## Eine Strecke bauen

Alle Teile werden an der normalen Werkbank unter **Tüfteln** hergestellt. Im Kreativmodus findest du sie über die Suche nach „Pandi“.

| Teil | Material | Platzierung |
| --- | --- | --- |
| ![Rampe](resources/Common/Icons/ItemsGenerated/Pandi_Rail_Slope.png) Steigungsschiene | 1 Schiene | Auf den unteren Bodenblock setzen und die hohe Seite zum nächsten, einen Block höheren Gleis drehen. Die gleiche Schiene funktioniert bergab. |
| ![Weiche](resources/Common/Icons/ItemsGenerated/Pandi_Rail_Switch.png) T-Weiche | 1 Schiene und 1 Eisenbarren | Die drei offenen Seiten mit den anschließenden Gleisen verbinden. Der Zug kann zwischen zwei Ausgängen wählen. |
| ![Prellbock](resources/Common/Icons/ItemsGenerated/Pandi_Rail_Buffer.png) Prellbock | 1 Schiene und 1 Holzbrett | Am Streckenende anstelle der letzten Schiene setzen. Die offene Seite zeigt zum ankommenden Zug. |

Bei der Anfahrt auf ein offenes Gleisende erscheint automatisch ein Prellbock. Die letzte Schiene bleibt erhalten. Der Zug hält auf ihrer Mitte. Das temporäre Modell verschwindet, sobald der Zug wegfährt oder alle aussteigen. Ein selbst gebauter Prellbock bleibt stehen und beendet die Strecke auch dann, wenn dahinter noch Gleise liegen.

## Pandis Lore

![Modell der Lore aus Blender](art/Cart.png)

[Blender-Vorschau mit zwei fahrenden Loren](art/Cart.mp4) · [Bearbeitbares 3D-Modell](art/Cart.blend)

An der Werkbank unter **Tüfteln** kostet die normale Lore zwölf Eisenbarren. Die Mod verwendet weiter den Spielgegenstand `Rail_Kart`. Bereits platzierte Loren erhalten in der aktiven Welt ebenfalls das neue Aussehen. Im normalen Modus lässt die Lore beim Abbau ihren Gegenstand fallen. Im Kreativmodus verschwindet sie wie im Grundspiel.

Der Wagen hat Eichenbretter, genietete Stahlkanten, eine Messinglaterne und seitliche Panda-Plaketten. Der obere Rand ist knapp drei Viertel eines Blocks lang. Im Innenraum liegt ein flaches Polster. Fahrer und Mitfahrer sitzen auf den angewinkelten Unterschenkeln. Die [Kniepose](resources/Common/Characters/Animations/PandiRailway/Kneel.blockyanim) bewegt nur die Beine. Die Mod spielt sie als eigene [Aktion](resources/Server/Item/Animations/PandiRailway.json) ab und beendet sie beim Aussteigen. Sie ersetzt weder das Spielermodell noch den Skin.

Falls nach einer Fahrt mit Version 1.0.4 Haare oder Kleidung fehlen, nach dem Update die Welt verlassen und erneut öffnen. Hytale lädt dann das Spielermodell und den Skin gemeinsam. Eine Änderung am gespeicherten Outfit ist dafür nicht nötig.

Jede Lore behält beim Einsteigen, Ankuppeln und Richtungswechsel ihre eigene Ausrichtung. Zwei entgegengesetzt aufgestellte Wagen können gemeinsam fahren. Alle vier Räder jeder Lore rollen passend zu ihrem Wagenkasten. Ein durchgehender Stahlstreifen bildet die Lauffläche jedes Rads.

## Zusammen fahren

Setze eine normale Lore pro Gleisfeld direkt hinter die nächste. Die Wagen kuppeln sich automatisch. Die Wagen bleiben ohne sichtbare Verbindungsstange gekoppelt. Auf der Geraden und auf durchgehenden Steigungen beträgt der Abstand von Mitte zu Mitte einen Block. An einem Knick zwischen zwei Steigungen ist der direkte Abstand kurz etwas kleiner als der Weg entlang des Gleises. In einer engen Kurve lässt die Mod den Ecken der Wagenkästen mehr Platz. Eine freie Schiene zwischen den Wagen trennt zwei Züge.

Du kannst auch vorwärts oder rückwärts auf eine stehende Lore oder ein freies Ende eines stehenden Zuges zufahren. Beim Kontakt hält dein Zug an und kuppelt die Wagen an. Du bleibst am Steuer. Drücke **W** oder **S** erneut, um mit allen Wagen weiterzufahren.

Schau im Stand entlang der Strecke und drücke **W**. Der Zug fährt in diese Richtung, auch wenn die Lore dafür rückwärts rollen muss. Solange er rollt, kannst du dich umsehen, W loslassen und erneut drücken. Die Richtung bleibt gleich. Erst nach einem vollständigen Halt legt ein neuer Druck auf W die Richtung wieder fest. Bei einem Blick genau quer zum Gleis bleibt die bisherige Richtung erhalten.

Wer zuerst einsteigt, fährt den Zug. Die Loren warten, bis der Fahrer losfährt. Auch unbesetzte Wagen fahren mit. Wenn der Fahrer aussteigt, übernimmt ein verbleibender Fahrgast. Ohne Fahrgäste bleibt der Zug stehen.

| Taste | Wirkung |
| --- | --- |
| **F** | Einsteigen oder aussteigen |
| **W** | Im Stand die Blickrichtung übernehmen und beschleunigen. Bei Rückwärtsfahrt zuerst bremsen. |
| **S** | Bremsen. Halte S über den Stillstand hinaus, um rückwärts zu fahren. |
| **A** oder **D** | Vor der Weiche links oder rechts wählen. Halte die Taste, bis die Zugspitze in die Weiche einfährt. |

Nach zwei Sekunden erreichst du das Höchsttempo von fünf Blöcken pro Sekunde. Wenn du W oder S loslässt, rollt der Zug bei vollem Tempo auf freier Strecke noch etwa 19 Blöcke in knapp acht Sekunden. Mit der Gegentaste bremst du aus voller Fahrt in weniger als einer Sekunde.

Ohne Richtungswahl fährt der Zug nach Möglichkeit geradeaus. Die Weiche richtet sich nach der Fahrtrichtung des Zuges. Du kannst dich dabei umsehen. Am Gleisende hält der ganze Zug. Mit der Gegentaste kannst du wieder wegfahren.

### Optionale Befehle

| Befehl | Wirkung |
| --- | --- |
| `/zug` | Hilfe anzeigen |
| `/zug stopp` | Den ganzen Zug anhalten |
| `/zug start` | Automatisch weiterfahren, bis du mit W oder S übernimmst |
| `/zug zurück` oder `/zug zurueck` | Umkehren und vom anderen Zugende aus losfahren |
| `/zug links`, `/zug rechts`, `/zug geradeaus` | Die nächste echte Abzweigung vorwählen. Die Vorwahl hat Vorrang vor A und D. |

Die Mod steuert normale Loren in der aktivierten Welt. Bei fehlenden, falsch ausgerichteten oder noch nicht geladenen Schienen fährt der Zug nicht weiter.

## Privater Fahrtest ohne Spielclient

Im Stammverzeichnis des Projekts mit Python 3, Java 25 und einer lokalen Hytale-Installation für Release 0.8.3 ausführen. Die Flatpak-Installation unter `~/.var/app/com.hypixel.HytaleLauncher/data/Hytale` wird automatisch erkannt. Bei einer anderen Installation muss `HYTALE_HOME` auf das Verzeichnis zeigen, in dem `install` und `UserData` liegen. Unter `install/release/package/game/latest` müssen `Assets.zip` und `Server/HytaleServer.jar` vorhanden sein.

```sh
python3 build.py railway --headless
```

Der Befehl baut die Mod, prüft die Java-Fahrlogik und die Modellgeometrie und startet dann nacheinander zwei lokale Server. Jeder Lauf bekommt eine leere temporäre Welt und ein separates [Test-Plugin](test/smoke/Smoke.java). Beide Server binden sich ausschließlich an `127.0.0.1:0`. Das Betriebssystem wählt den lokalen Port. Der Server läuft offline, braucht keinen Spielclient und beendet sich nach dem Test. Die bestehenden Spielstände und installierten Mods bleiben unberührt.

| Test mit zwei simulierten Fahrgästen | Geprüftes Verhalten | Protokoll im Projektordner |
| --- | --- | --- |
| `seat` | Kniesitz, Aussteigen, Wagenorientierung, erneuter Druck auf W beim Rollen und im Stand, Gegenbremsen und Abstand auf fünf Steigungsschienen | `dist/railway/tests/seat.log` |
| `coupling` | Warten nach dem Einstieg, Beschleunigung, Ausrollen, Halt und Ankuppeln an eine dritte Lore, Rückwärtsfahrt, Stillstand und Drehsinn der Räder für beide Ausrichtungen | `dist/railway/tests/coupling.log` |

Bei Erfolg erscheinen `Railway seat PASS` und `Railway coupling PASS`. Bei einem Fehler im jeweiligen Log nach `SMOKE` und der ersten Exception suchen. Jeder Server hat 120 Sekunden Zeit und muss `SMOKE PASS` und `Shutdown completed` melden. Erst nach beiden erfolgreichen Durchläufen ersetzt das Skript die JAR in `dist`. Für eine anschließende lokale Installation im selben Durchgang `--install` ergänzen.

Die Tests senden echte Eingabeereignisse an den Server. Zwei simulierte Fahrgäste erhalten jeweils einen eigenen Skin. Der Test schlägt fehl, wenn sich während der Fahrt oder beim Aussteigen das Spielermodell oder der Skin ändert. Außerdem prüft er die Radstellungen, die Registrierung der Kniepose sowie die Start- und Stoppnachrichten an den eigenen Client. Der Geometrietest misst den Platz für die angewinkelten Beine mit Lederstiefeln und schweren Stiefeln am lokal installierten Spielermodell. Besonders große Ausrüstungsstücke können weiter herausragen. Die sichtbare Fußposition eines Spielers und die Darstellung im Client lassen sich nur im Spiel beurteilen. Für die Sichtprüfung im Client von Hytale 0.8.3 so vorgehen.

1. Vor dem Einstieg Haare, Kleidung und Schuhe prüfen. Mit F einsteigen und in der Außenansicht die Kamera seitlich drehen.
2. Im Stand und beim Fahren mit W prüfen, ob Knie und Schuhe im Wagen bleiben. Die goldene Markierung am Rad beim Anfahren, Anhalten und Rückwärtsfahren beobachten.
3. Mit F aussteigen, gehen und erneut einsteigen. Die Figur muss das gleiche Outfit behalten und außerhalb der Lore normal laufen.
4. Im neuesten `UserData/Logs/*_client.log` nach `No animation with id PandiRailKneel` suchen. Diese Meldung bedeutet, dass der Client die Pose nicht auflösen konnte, selbst wenn der Server alle Tests besteht.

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

Die [Blender-Datei](art/Railway.blend) enthält alle sieben Modelle einschließlich beider Kurven. Das Skript [railway.py](art/railway.py) exportiert die Blockmodelle und rendert die Vorschau. Nur in einer frischen Sitzung ausführen, da das Skript die Szene zurücksetzt. Die Texturen für [Eichenholz](art/Oak.png), [Metall und Stirnholz](art/Forge.png) und [Warnmarkierungen](art/Materials.png) stammen aus Imagegen. Die Inventarsymbole zeigen gerenderte Ansichten der Modelle.

Für den Export mit Blender 5.3 wird Shapely 2.1 für das in Blender enthaltene Python 3.13 benötigt. Ein lokaler Build kann die Bibliothek über einen separaten Ordner laden.

```sh
uv pip install --target dist/rail-libs --python-version 3.13 --only-binary :all: --no-deps shapely==2.1.2
blender -b --factory-startup --python-exit-code 1 --python mods/railway/art/railway.py -- --libraries "$PWD/dist/rail-libs"
```

Nach dem Gleisexport die Lore neu erzeugen. Das optionale zweite Skript rendert zwei Loren in Blender. Es zeigt Vorwärtsfahrt, Halt und Rückwärtsfahrt mit den Radstellungen aus der Mod.

```sh
blender -b --factory-startup --python-exit-code 1 --python mods/railway/art/cart.py
blender -b --factory-startup --python-exit-code 1 --python mods/railway/art/preview_cart.py
ffmpeg -framerate 24 -start_number 1 -i dist/railway/CartFrames/cart-%04d.png -c:v libx264 -pix_fmt yuv420p -crf 15 -movflags +faststart -an dist/railway/Pandi-Lore.mp4
```

## UV-Mapping

Alle Gleise und der platzierbare Prellbock verwenden [eine gemeinsame Textur mit 512 × 512 Pixeln](resources/Common/Blocks/Tinkering/Rails/Rail_Texture.png). Die Gerade besteht aus drei Schwellen, sechs Halteplatten und zwei durchgehenden Stahlprofilen. Die Platten enthalten die Schraubenköpfe und deren Schatten. Für die Balken gibt es vier Oberseiten, zwei Längsseiten und eine eigene Stirnholzfläche. Für den automatisch eingeblendeten Prellbock verlangt Hytale eine Textur außerhalb des Blockordners. Der Export packt dessen Flächen auf eine zweite Karte mit 128 × 128 Pixeln. Die Steigungen bestehen aus geschlossenen Stahlprofilen mit bündigen Anschlüssen. Die großen Materialvorlagen bleiben außerhalb der Mod.

[railheads.py](art/railheads.py) berechnet die Längsmaserung des Stahls entlang der Fahrwege und erzeugt aus den Umrissen die senkrechten Seitenwände. Beide Kurven teilen sich eine gedrehte UV-Insel. Die Weiche hat eine eigene Lauffläche mit Aussparungen für die Spurkränze. Beim Export werden Spurweite und Farbe an den Anschlüssen mit der Geraden verglichen. [geometry.py](test/geometry.py) prüft mit `--test` die UV-Grenzen, die gemeinsame Textur und überlappende Flächen.
