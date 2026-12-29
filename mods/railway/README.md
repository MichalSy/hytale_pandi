# Pandi's Railway Mod 1.0.0

Server-Mod für Hytale Release 0.8.3. Sie steuert normale Loren auf vorhandenen Schienen und ergänzt drei Bauteile. Bei einer gemeinsamen Welt installiert der Host die Mod und aktiviert sie in den Welteinstellungen.

## Eine Strecke bauen

Alle Teile werden an der normalen Werkbank unter **Tüfteln** hergestellt. Im Kreativmodus findest du sie über die Suche nach „Pandi“.

| Teil | Material | Platzierung |
| --- | --- | --- |
| ![Rampe](resources/Common/Icons/ItemsGenerated/Pandi_Rail_Slope.png) Steigungsschiene | 1 Schiene | Auf den unteren Bodenblock setzen und die hohe Seite zum nächsten, einen Block höheren Gleis drehen. Die gleiche Schiene funktioniert bergab. |
| ![Weiche](resources/Common/Icons/ItemsGenerated/Pandi_Rail_Switch.png) T-Weiche | 1 Schiene und 1 Eisenbarren | Die drei offenen Seiten mit den anschließenden Gleisen verbinden. Der Zug kann zwischen zwei Ausgängen wählen. |
| ![Prellbock](resources/Common/Icons/ItemsGenerated/Pandi_Rail_Buffer.png) Prellbock | 1 Schiene und 1 Holzbrett | Am Streckenende anstelle der letzten Schiene setzen. Die offene Seite zeigt zum ankommenden Zug. |

Bei der Anfahrt auf ein offenes Gleisende erscheint automatisch ein Prellbock. Die letzte Schiene bleibt erhalten. Der Zug hält auf ihrer Mitte. Das temporäre Modell verschwindet, sobald der Zug wegfährt oder alle aussteigen. Ein selbst gebauter Prellbock bleibt stehen und beendet die Strecke auch dann, wenn dahinter noch Gleise liegen.

## Zusammen fahren

1. Setze pro Gleisfeld eine normale Lore direkt hinter die nächste. Eine freie Schiene zwischen den Wagen trennt zwei Züge. Für den Start eignet sich eine Gerade.
2. Schau beim Einsteigen in Fahrtrichtung. Wer zuerst einsteigt, fährt den Zug. Die Abfahrt beginnt nach drei Sekunden. Mit `/zug stopp` kannst du auf weitere Mitfahrer warten. Auch unbesetzte Wagen fahren mit.
3. Schau vor der Weiche deutlich nach links oder rechts (mindestens 30 Grad) und halte die Richtung, bis die Zugspitze abbiegt. Ohne Auswahl fährt der Zug nach Möglichkeit geradeaus. Hat eine T-Weiche nur links und rechts zur Wahl, gib die Richtung am besten vorher per Befehl vor.
4. Zum Aussteigen nutze die normale Absteigen-Taste. Steigt der Fahrer aus, übernimmt ein verbleibender Fahrgast. Ohne Fahrgäste bleibt der Zug stehen.

| Befehl | Wirkung |
| --- | --- |
| `/zug` | Hilfe anzeigen |
| `/zug stopp` | Den ganzen Zug anhalten |
| `/zug start` | Direkt losfahren oder nach einem Halt weiterfahren |
| `/zug zurück` oder `/zug zurueck` | Umkehren und vom anderen Zugende aus losfahren |
| `/zug links`, `/zug rechts`, `/zug geradeaus` | Die nächste echte Abzweigung vorwählen. Die Wahl hat Vorrang vor der Blickrichtung. |

Die Mod bewegt alle normalen Loren in der aktivierten Welt. Bei fehlenden, falsch ausgerichteten oder noch nicht geladenen Schienen fährt der Zug nicht weiter. Bei einem besetzten Gleis oder einer unterbrochenen Strecke nach dem Freiräumen oder Reparieren `/zug start` eingeben.

## Bauen und prüfen

Aus dem Stammordner des Repositorys mit Python 3, JDK 25 und einer lokalen Hytale-Installation ausführen. `HYTALE_HOME` kann auf den Ordner mit `install` und `UserData` gesetzt werden.

```sh
python3 build.py railway --test
python3 tools/validate.py dist/Pandi_Railway_Mod.jar --boot
python3 tools/validate.py dist/Pandi_Railway_Mod.jar
python3 build.py railway --install
```

Der Server wird nur zum Kompilieren und Prüfen verwendet. Das Paket enthält das Plugin und seine Spielinhalte. Testklassen, Blender-Dateien und der Hytale-Server bleiben außerhalb der JAR.

Die [Blender-Datei](art/Railway.blend) enthält die drei Modelle. Das Skript [railway.py](art/railway.py) erzeugt sie in einer separaten Blender-Sitzung, exportiert die Blockmodelle und rendert die Vorschau. Nur in einer frischen Sitzung ausführen, da das Skript die Szene zurücksetzt. Die Bildtextur und die Symbole für Rampe und Prellbock stammen aus Imagegen. Das Symbol der Weiche ist eine gerenderte Ansicht des Modells.
