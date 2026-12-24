"""Build independent Hytale packs. Only install a pack when explicitly requested."""
import argparse
import json
import os
from pathlib import Path
import shutil
import tempfile
import zipfile

root = Path(__file__).resolve().parent
mods = root / 'mods'
default_home = Path.home() / '.var/app/com.hypixel.HytaleLauncher/data/Hytale'
parser = argparse.ArgumentParser()
parser.add_argument('mod', choices=sorted(p.name for p in mods.iterdir() if p.is_dir()))
parser.add_argument('--install', action='store_true')
args = parser.parse_args()
source = mods / args.mod
manifest = json.loads((source / 'manifest.json').read_text())
output = root / 'dist' / f"Pandi_{args.mod.title()}_Mod.zip"
output.parent.mkdir(exist_ok=True)
with zipfile.ZipFile(output, 'w', compression=zipfile.ZIP_DEFLATED) as archive:
    for path in sorted(source.rglob('*')):
        if path.is_file() and not path.name.startswith('.'):
            if path.suffix in ('.json', '.blockymodel'):
                json.loads(path.read_text())
            archive.write(path, path.relative_to(source))
print(output)
if args.install:
    target = Path(os.environ.get('HYTALE_HOME', default_home)) / 'UserData/Mods'
    if not target.is_dir():
        parser.error('Set HYTALE_HOME to the Hytale directory containing UserData/Mods')
    with tempfile.TemporaryDirectory(dir=target) as tmp:
        staged = Path(tmp) / output.name
        shutil.copyfile(output, staged)
        staged.replace(target / output.name)
    print(target / output.name)
