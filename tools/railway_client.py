"""Kiko-Helfer für manuelle Tests im aktiven Hytale-Fenster unter Linux."""
import argparse
import os
from pathlib import Path
import re
import struct
import subprocess
import tempfile


def arguments():
    parser = argparse.ArgumentParser(
        description=__doc__,
        epilog='DISPLAY=:0. RAIL_KIKO überschreibt ~/.local/share/hytale_pandi/rail-kiko. '
               'Für pos die Originalgröße des PNG verwenden, ohne Skalierung oder Zuschnitt.')
    commands = parser.add_subparsers(dest='command', required=True)
    shot = commands.add_parser('shot', aliases=['win'], help='Fenster als PNG sichern, bei Bedarf über photo')
    shot.add_argument('file', type=Path, metavar='BILD.png')
    video = commands.add_parser('video', help='Nur das Spielfenster als stummes MP4 aufnehmen')
    video.add_argument('file', type=Path, metavar='CLIP.mp4')
    video.add_argument('--seconds', type=int, default=5, help='1 bis 120 Sekunden, Standard 5')
    for name, help_text in [('pos', 'Linksklick in unskalierten Fensterpixeln ab links oben'),
                            ('look', 'Maus relativ bewegen, pro Achse -2000 bis 2000')]:
        cmd = commands.add_parser(name, help=help_text)
        cmd.add_argument('x', type=int, metavar='X')
        cmd.add_argument('y', type=int, metavar='Y')
    keys = commands.add_parser('keys', help='Spieltaste drücken, z. B. Eingabe, Leerzeichen, Umschalt+W, F8')
    keys.add_argument('key')
    scroll = commands.add_parser('scroll', help='Mausrad an aktueller Position drehen, benötigt rail-kiko-scroll')
    scroll.add_argument('lines', type=int, help='1 für abwärts, -1 für aufwärts')
    text = commands.add_parser('text', help='Einzeiligen Spieltext tippen, ohne Eingabe zu drücken')
    text.add_argument('value')
    hold = commands.add_parser('hold', help='WASD, F oder V halten, z. B. hold wd 800')
    hold.add_argument('chord', type=str.lower)
    hold.add_argument('ms', type=int, help='1 bis 4000 Millisekunden')
    args = parser.parse_args()
    if args.command == 'video' and not 1 <= args.seconds <= 120:
        video.error('Dauer außerhalb von 1 bis 120 Sekunden')
    if args.command == 'scroll' and not 1 <= abs(args.lines) <= 12:
        scroll.error('Eine bis zwölf Stufen pro Richtung angeben')
    if args.command == 'hold':
        if not re.fullmatch('[wasdfv]{1,4}', args.chord) or len(set(args.chord)) != len(args.chord):
            hold.error('Eine bis vier verschiedene Tasten aus WASDFV angeben')
        if not 1 <= args.ms <= 4000:
            hold.error('Dauer außerhalb von 1 bis 4000 Millisekunden')
    if args.command == 'look' and max(abs(args.x), abs(args.y)) > 2000:
        parser.error('Mausbewegung außerhalb von -2000 bis 2000')
    if args.command == 'pos' and min(args.x, args.y) < 0:
        parser.error('Fensterkoordinaten müssen positiv oder null sein')
    if args.command == 'text' and not args.value.isprintable():
        text.error('Nur druckbare Zeichen in einer Zeile verwenden')
    if args.command == 'keys':
        args.key = args.key.lower().replace('leertaste', 'leerzeichen')
        if not re.fullmatch(r'(?:(?:umschalt|shift)\+)?(?:[a-z0-9äöüß]|f(?:[1-9]|1[012])|esc|escape|'
                            r'enter|eingabe|space|leerzeichen|tab|backspace|entf|del|strg|ctrl|shift|'
                            r'umschalt|auf|ab|links|rechts|arrow(?:up|down|left|right)|pos1|ende)', args.key):
            keys.error('Unbekannte Spieltaste. Für Text bitte text verwenden.')
    return args


def active_window():
    def query(*args):
        return subprocess.check_output(['/usr/bin/xdotool', *args], stderr=subprocess.DEVNULL,
                                       timeout=3).rstrip(b'\n')

    window = query('getactivewindow')
    if not window.isdigit() or query('getwindowname', window) != b'Hytale':
        raise SystemExit('Abbruch. Hytale muss im Vordergrund sein.')
    return window.decode('ascii')


def main():
    args = arguments()
    default = 'rail-kiko-scroll' if args.command == 'scroll' else 'rail-kiko'
    helper = Path(os.environ.get('RAIL_KIKO', f'~/.local/share/hytale_pandi/{default}')).expanduser()
    if not helper.is_file() or not os.access(helper, os.X_OK):
        raise SystemExit('rail-kiko fehlt oder ist nicht ausführbar. RAIL_KIKO prüfen.')
    os.environ['DISPLAY'] = ':0'
    window = active_window()
    os.environ['RAIL_WINDOW_ID'] = window

    def run(*params):
        if active_window() != window:
            raise SystemExit('Abbruch. Das aktive Fenster hat gewechselt.')
        return subprocess.run([helper, *map(str, params)], check=False).returncode

    cmd = args.command
    if cmd == 'scroll':
        return run(cmd, args.lines)
    if cmd in ('pos', 'look'):
        return run(cmd, args.x, args.y)
    if cmd == 'hold':
        return run(cmd, args.chord, args.ms)
    if cmd in ('keys', 'text'):
        return run(cmd, args.key if cmd == 'keys' else args.value)

    video = cmd == 'video'
    suffix = '.mp4' if video else '.png'
    target = args.file.expanduser().absolute()
    if target.suffix.lower() != suffix:
        raise SystemExit(f'Dateiendung {suffix} erforderlich.')
    # Keep incomplete captures private. The helper prints READY on the first video frame.
    with tempfile.TemporaryDirectory(dir=target.parent) as tmp:
        output = Path(tmp) / ('hytale' + suffix)
        status = run('video', window, output, args.seconds) if video else run('win', output)
        if status and not video:
            status = run('photo', output)
        if status or not output.is_file() or not output.stat().st_size or active_window() != window:
            raise SystemExit('Aufnahme fehlgeschlagen oder Fenster gewechselt.')
        if not video:
            with output.open('rb') as image:
                w, h = struct.unpack_from('>II', image.read(24), 16)
            print(f'{w} × {h} Pixel, unskaliert')
        output.replace(target)
        print(target)


if __name__ == '__main__':
    try:
        raise SystemExit(main())
    except (OSError, subprocess.SubprocessError, struct.error) as error:
        raise SystemExit(f'Kiko-Aufruf fehlgeschlagen: {error}') from None
