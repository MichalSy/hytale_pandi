"""Start Hytale in a temporary directory, isolated from existing worlds and mods."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

parser = argparse.ArgumentParser()
parser.add_argument('pack', type=Path)
parser.add_argument('--boot', action='store_true', help='Boot a local server and stop it')
args = parser.parse_args()
home = Path(os.environ.get('HYTALE_HOME', Path.home() / '.var/app/com.hypixel.HytaleLauncher/data/Hytale'))
game = home.resolve() / 'install/release/package/game/latest'
with tempfile.TemporaryDirectory() as work:
    mods = Path(work) / 'mods'
    mods.mkdir()
    shutil.copyfile(args.pack, mods / args.pack.name)
    mode = ['--boot-command', 'stop'] if args.boot else ['--validate-assets', '--shutdown-after-validate']
    subprocess.run(['java', '-Xmx4G', '-jar', game / 'Server/HytaleServer.jar',
                    '--assets', game / 'Assets.zip', '--bind', '127.0.0.1:0',
                    '--auth-mode', 'offline', '--disable-sentry', *mode],
                   cwd=work, check=True, timeout=240)
