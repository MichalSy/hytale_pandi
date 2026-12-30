# Pandi's Mods

Eigenständige Mods für Hytale Release 0.8.3. Jedes Thema hat einen eigenen Ordner, eine eigene Version und eine separat installierbare Datei.

## Pandi's Railway Mod

![Gerade, Kurven, Kreuzung, Steigung, T-Weiche und Prellbock aus Blender](mods/railway/art/Railway.png)

[Anleitung und Quellcode](mods/railway) · [Blender-Modell](mods/railway/art/Railway.blend) · [Loren in Bewegung (Blender)](mods/railway/art/Cart.mp4)

Baue die ganze Strecke mit der **normalen Schiene**. An der Werkbank unter **Tüfteln** erhältst du für zwei Holzbretter und einen Eisenbarren vier Schienen. Aus den Nachbarfeldern ergeben sich automatisch Geraden, Kurven, Weichen, Kreuzungen und Steigungen. An jedem offenen Ende steht ein Prellbock, auch ohne Lore. Wenn du eine Lücke schließt, verbinden sich die Gleise wieder.

Steige mit **F** ein. Schau im Stand in die gewünschte Fahrtrichtung, halte **W** zum Beschleunigen und lass zum Ausrollen los. Die Lore dreht sich beim Einstieg und beim Richtungswechsel nicht um. Erst nach einem Halt entscheidet ein neuer Druck auf **W** wieder anhand der Blickrichtung. **S** bremst und fährt bei längerem Halten rückwärts. Halte an der Weiche **A** für links oder **D** für rechts. Am Gleisende hält der Zug. Beim Auffahren auf eine stehende Lore hält er an und kuppelt sie automatisch an. Drücke **W** oder **S** erneut, um gemeinsam weiterzufahren.

Beim Einsteigen werden beide Hände frei. Die Schnellleiste, der Slotwechsel und das Bauen bleiben bis zum Aussteigen gesperrt. Danach ist wieder der vorherige Slot aktiv.

Im Stand dreht sich die Figur mit deiner Blickrichtung. Während der Fahrt kannst du dich frei umschauen. Beim Einsteigen behältst du deine Perspektive. In der Außenansicht bleibt die normale Schulterkamera von Hytale aktiv. In der Ego-Ansicht folgt der Blick Kurven und Steigungen mit leichter Verzögerung. Mit **V** wechselst du in der Lore zwischen Ego- und Außenansicht. Der Hebel zeigt Fahrtrichtung und Geschwindigkeit an, der Tacho die Geschwindigkeit in ganzen km/h. Beide folgen der Bewegung auch beim Ausrollen. Das Rollgeräusch passt sich dem Tempo an. Bei schneller Fahrt hörst du den Aufprall am Prellbock. Beim Beschleunigen und Bremsen kommen eigene Geräusche hinzu.

## Pandi's Playground Mod

![Trampolin mit Panda-Motiv](mods/playground/Common/Icons/ItemsGenerated/Pandi_Trampoline.png)

[Ältere ZIP (1.1.0)](https://github.com/MichalSy/hytale_pandi/releases/download/playground-v1.1.0/Pandi_Playground_Mod.zip) · [Quellordner](mods/playground)

Das erste Spielgerät ist ein flaches Trampolin mit einem Panda in der Mitte. Es belegt ein Feld und ist in Ruhe 1/16 Block hoch.

1. Suche im Kreativinventar nach „Pandi“ oder stelle das Trampolin an der Werkbank unter Tinkering aus 2 Holzstämmen, 4 Fasern und 1 leichtem Leder her.
2. Lege es auf einen Block mit geschlossener Oberseite. Lass nach oben Platz.
3. Laufe über den Panda oder lande auf ihm. Die Mitte löst beim Kontakt einen senkrechten Impuls für Spieler aus. Bei erneuter Landung kann das Trampolin wieder auslösen.

Die Kollisionsfläche ist mittig und 0,22 Blöcke breit. Auch der Körper des Spielers hat eine Breite, deshalb kann der Sprung schon kurz vor der Mitte auslösen. Ziele beim Abbauen auf den Panda. Für den ersten Test empfehlen wir den Kreativmodus. Die Mod enthält keinen eigenen Fallschadenschutz.

### Neu in 1.1.1

Die Sprungfläche federt kurz ein, hebt sich bis auf 9/32 Block und schwingt zurück. Der Boden bleibt fest. Beim Landen entfällt der farbige Staub. Die Partikeltexturen haben jetzt die vom Client geforderten 32 × 32 Pixel. Die aktuelle ZIP lässt sich mit `python3 build.py playground` bauen.

### Neu in 1.1.0

Der Absprung ist kräftiger. Goldene Sterne und türkise Funken steigen vom Trampolin auf. Ein kurzer, mit ElevenLabs erzeugter Federklang variiert leicht in der Tonhöhe. Der Wassereffekt entfällt.

## Installation und Updates

Kopiere die JAR für Railway oder die ZIP für Playground ungeöffnet in den globalen Ordner `UserData/Mods`. Starte Hytale neu und aktiviere die gewünschte Mod in den Einstellungen der Welt.

- Linux mit Flatpak verwendet `~/.var/app/com.hypixel.HytaleLauncher/data/Hytale/UserData/Mods`.
- Windows verwendet `%APPDATA%\Hytale\UserData\Mods`.

Der [globale Mod-Ordner](https://docs.hytale.com/creating-content/asset-packs/) liegt außerhalb der aktualisierten Spielinstallation. Ersetze bei einem Mod-Update die gleichnamige Datei. Lege keine zweite Kopie im Weltordner an. Sichere Welten vor Versionswechseln. Die Dateien bleiben bei normalen Spielupdates erhalten, die Kompatibilität kann sich ändern.

## Entwicklung

Für neue Themen unter `mods/<thema>/` ein eigenes Pack mit `manifest.json` und dem Namen `Pandi's <Thema> Mod` erstellen. Zusammengehörige Gegenstände teilen sich ein Pack. Die IDs und Dateinamen veröffentlichter Inhalte beibehalten.

Aus dem Projektordner mit Python 3 bauen und optional lokal installieren. Für andere Installationspfade die Umgebungsvariable `HYTALE_HOME` auf den Ordner mit `UserData` und `install` setzen.

```sh
python3 build.py playground
python3 build.py playground --install
python3 build.py railway --test --install
python3 build.py railway --test --headless
```

Für Railway schließt `--headless` die Tests von `--test` ein. Die Sitz- und Kupplungstests starten jeweils einen lokalen Offline-Server in einer eigenen temporären Welt. Die Protokolle liegen unter `dist/railway/tests/seat.log` und `dist/railway/tests/coupling.log`. Das Test-Plugin bleibt außerhalb der fertigen Mod.

Die fertigen Dateien liegen in `dist/`. Für Railway sind ein JDK 25 und der lokal installierte Hytale-Server 0.8.3 erforderlich. Die Grafik ist enthalten. Nur zum erneuten Erzeugen des Modells und der Texturen wird Pillow für `python3 tools/trampoline.py` und `python3 tools/sparks.py` benötigt.

Die folgenden Prüfungen benötigen Java 25 und den lokal installierten Release-Server. Sie verwenden ein temporäres Verzeichnis ohne vorhandene Spielstände. Beim Starttest im Log auf die Zeilen „Loaded pack“ und „Hytale Server Booted“ achten.

```sh
python3 tools/validate.py dist/Pandi_Playground_Mod.zip --boot
python3 tools/validate.py dist/Pandi_Playground_Mod.zip
```

Zum Testen im Spiel die Kante streifen, über die Mitte laufen, von oben auf die Mitte fallen und anschließend seitlich abspringen. Auch Abbau und erneutes Platzieren prüfen.

### Sprungmechanik für 0.8.3

Die Kollision nutzt zwei Spielmodusprüfungen. In Hytale 0.8.3 überspringen beide Prüfungen den Modusvergleich bei Nichtspielern. Ein Spieler verfehlt genau eine der beiden Bedingungen und löst über deren `Failed`-Zweig die gemeinsame Interaktion `Pandi_Bounce` aus. So bleiben Tiere am Boden. Die Interaktion setzt die Geschwindigkeit direkt und löst einmalig Klang und Partikel aus. Die eingebaute LaunchPad-Interaktion würde zusätzlich immer den Wassereffekt abspielen.
