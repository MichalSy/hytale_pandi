# Pandi's Railway Mod 1.0.2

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

## Zusammen fahren

Setze eine normale Lore pro Gleisfeld direkt hinter die nächste. Die Wagen kuppeln sich automatisch. Auf der Geraden bleibt der Abstand von einer Wagenmitte zur nächsten genau ein Block. Eine freie Schiene zwischen den Wagen trennt zwei Züge.

Du kannst auch vorwärts oder rückwärts auf eine stehende Lore oder ein freies Ende eines stehenden Zuges zufahren. Beim Kontakt hält dein Zug an und kuppelt die Wagen an. Du bleibst am Steuer. Drücke **W** oder **S** erneut, um mit allen Wagen weiterzufahren.

Schau beim Einsteigen in die gewünschte Fahrtrichtung. Wer zuerst einsteigt, fährt den Zug. Die Loren warten, bis der Fahrer losfährt. Auch unbesetzte Wagen fahren mit. Wenn der Fahrer aussteigt, übernimmt ein verbleibender Fahrgast. Ohne Fahrgäste bleibt der Zug stehen.

| Taste | Wirkung |
| --- | --- |
| **F** | Einsteigen oder aussteigen |
| **W** | Vorwärts beschleunigen. Bei Rückwärtsfahrt zuerst bremsen. |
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

## Bauen und prüfen

Aus dem Stammordner des Repositorys mit Python 3, JDK 25 und einer lokalen Hytale-Installation ausführen. `HYTALE_HOME` kann auf den Ordner mit `install` und `UserData` gesetzt werden.

```sh
python3 build.py railway --test
python3 tools/validate.py dist/Pandi_Railway_Mod.jar --boot
python3 tools/validate.py dist/Pandi_Railway_Mod.jar
python3 build.py railway --install
```

Der Server wird nur zum Kompilieren und Prüfen verwendet. Das Paket enthält das Plugin und seine Spielinhalte. Testklassen, Blender-Dateien und der Hytale-Server bleiben außerhalb der JAR.

Die [Blender-Datei](art/Railway.blend) enthält alle sieben Modelle einschließlich beider Kurven. Das Skript [railway.py](art/railway.py) exportiert die Blockmodelle und rendert die Vorschau. Nur in einer frischen Sitzung ausführen, da das Skript die Szene zurücksetzt. Die Texturen für [Eichenholz](art/Oak.png), [Metall und Stirnholz](art/Forge.png) und [Warnmarkierungen](art/Materials.png) stammen aus Imagegen. Die Inventarsymbole zeigen gerenderte Ansichten der Modelle.

Für den Export mit Blender 5.3 wird Shapely 2.1 für das in Blender enthaltene Python 3.13 benötigt. Ein lokaler Build kann die Bibliothek über einen separaten Ordner laden.

```sh
uv pip install --target dist/rail-libs --python-version 3.13 --only-binary :all: --no-deps shapely==2.1.2
blender -b --factory-startup --python-exit-code 1 --python mods/railway/art/railway.py -- --libraries "$PWD/dist/rail-libs"
blender -b --factory-startup --python-exit-code 1 --python mods/railway/art/coupler.py
```

## UV-Mapping

Alle Gleise und der platzierbare Prellbock verwenden [eine gemeinsame Textur mit 512 × 512 Pixeln](resources/Common/Blocks/Tinkering/Rails/Rail_Texture.png). Die Gerade besteht aus drei Schwellen, sechs Halteplatten und zwei durchgehenden Stahlprofilen. Die Platten enthalten die Schraubenköpfe und deren Schatten. Für die Balken gibt es vier Oberseiten, zwei Längsseiten und eine eigene Stirnholzfläche. Für den automatisch eingeblendeten Prellbock verlangt Hytale eine Textur außerhalb des Blockordners. Der Export packt dessen Flächen auf eine zweite Karte mit 128 × 128 Pixeln. Die [Kuppelstange](art/coupler.py) verwendet dieselben Stahl- und Messingflächen. Die Steigungen bestehen aus geschlossenen Stahlprofilen mit bündigen Anschlüssen. Die großen Materialvorlagen bleiben außerhalb der Mod.

[railheads.py](art/railheads.py) berechnet die Längsmaserung des Stahls entlang der Fahrwege und erzeugt aus den Umrissen die senkrechten Seitenwände. Beide Kurven teilen sich eine gedrehte UV-Insel. Die Weiche hat eine eigene Lauffläche mit Aussparungen für die Spurkränze. Beim Export werden Spurweite und Farbe an den Anschlüssen mit der Geraden verglichen. [geometry.py](test/geometry.py) prüft mit `--test` die UV-Grenzen, die gemeinsame Textur und überlappende Flächen.
