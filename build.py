"""Build independent Hytale packs. Only install a pack when explicitly requested."""
import argparse
import json
import os
from pathlib import Path
import shutil
import struct
import subprocess
import sys
import tempfile
import zipfile

root = Path(__file__).resolve().parent
mods = root / 'mods'
default_home = Path.home() / '.var/app/com.hypixel.HytaleLauncher/data/Hytale'
parser = argparse.ArgumentParser()
parser.add_argument('mod', choices=sorted(p.name for p in mods.iterdir() if p.is_dir()))
parser.add_argument('--test', action='store_true', help='Run plugin tests before packaging')
parser.add_argument('--headless', action='store_true', help='Also run Railway tests on local servers (implies --test)')
parser.add_argument('--install', action='store_true')
args = parser.parse_args()
if args.headless:
    if args.mod != 'railway':
        parser.error('--headless is only available for railway')
    args.test = True
home = Path(os.environ.get('HYTALE_HOME', default_home))
game = home.resolve() / 'install/release/package/game/latest'
server = game / 'Server/HytaleServer.jar'
project = mods / args.mod
plugin = (project / 'src').is_dir()
source = project / 'resources' if plugin else project
manifest = json.loads((source / 'manifest.json').read_text())
extension = 'jar' if plugin else 'zip'
output = root / 'dist' / f"Pandi_{args.mod.title()}_Mod.{extension}"
output.parent.mkdir(exist_ok=True)


def compile_plugin(classes):
    if not server.is_file():
        parser.error('Set HYTALE_HOME to your installation with the release server')
    compiler = [os.environ.get('JAVAC', 'javac'), '--release', '25']
    if not shutil.which(compiler[0]):
        ecj = Path.home() / '.cache/hytale_pandi/ecj-3.44.0.jar'
        if not ecj.is_file():
            parser.error('Install JDK 25 or set JAVAC to its javac binary')
        compiler = ['java', '-jar', str(ecj), '-25']
        # ECJ needs a JDK module image even if java is provided by a standalone JRE.
        jdk = os.environ.get('ECJ_SYSTEM')
        if not jdk:
            images = sorted(Path('/usr/lib/jvm').glob('java-*/jmods/java.base.jmod'))
            if images:
                jdk = images[-1].parents[1]
        if jdk:
            compiler.extend(['--system', jdk])

    def compile_dir(folder, dest):
        subprocess.run([*compiler, '-encoding', 'UTF-8', '-proc:none', '-cp', os.pathsep.join(map(str, (server, classes))),
                        '-d', dest, *sorted(folder.rglob('*.java'))], check=True)

    compile_dir(project / 'src', classes)
    if args.test:
        tests = classes.parent / 'tests'
        tests.mkdir()
        compile_dir(project / 'test', tests)
        subprocess.run(['java', '-ea', '-cp', os.pathsep.join(map(str, (classes, tests, server))),
                        manifest['Main'].rsplit('.', 1)[0] + '.Tests'], check=True)
        geometry = project / 'test/geometry.py'
        if geometry.is_file():
            subprocess.run([sys.executable, geometry], check=True)


def test_railway_servers(package, tests):
    assets = game / 'Assets.zip'
    if not assets.is_file():
        parser.error(f'Missing Hytale assets at {assets}')
    if not (tests / 'smoke/Smoke.class').is_file():
        parser.error('Missing Railway test plugin in mods/railway/test/smoke')
    harness = package.parent / 'Smoke.jar'
    with zipfile.ZipFile(harness, 'w', compression=zipfile.ZIP_DEFLATED) as archive:
        archive.writestr('manifest.json', json.dumps({
            'Group': 'Sim', 'Name': 'Smoke', 'Version': '1.0.0',
            'ServerVersion': '=0.8.3', 'Main': 'smoke.Smoke',
        }))
        for cls in sorted((tests / 'smoke').rglob('*.class')):
            archive.write(cls, cls.relative_to(tests))

    logs = output.parent / 'railway/tests'
    logs.mkdir(parents=True, exist_ok=True)
    command = ['java', '-Xmx4G', '-jar', server, '--assets', assets, '--bind', '127.0.0.1:0',
               '--auth-mode', 'offline', '--disable-sentry', '--boot-command', 'trainsmoke']
    failed = False
    for case in ('seat', 'coupling'):
        # Each server gets its own world inside the temporary build directory.
        world = package.parent / case
        (world / 'mods').mkdir(parents=True)
        for jar in (package, harness):
            shutil.copyfile(jar, world / 'mods' / jar.name)
        log = logs / f'{case}.log'
        print(f'Railway {case} running ({log})', flush=True)
        try:
            with log.open('wb') as stream:
                result = subprocess.run(command, cwd=world, env=dict(os.environ, CASE=case, TWO='1'),
                                        stdin=subprocess.DEVNULL, stdout=stream, stderr=subprocess.STDOUT,
                                        timeout=120)
        except subprocess.TimeoutExpired:
            status = 'timeout after 120 seconds'
        else:
            text = log.read_text(encoding='utf-8', errors='replace')
            if result.returncode:
                status = f'server exited with code {result.returncode}'
            elif 'SMOKE PASS' not in text:
                status = 'missing SMOKE PASS'
            elif 'Shutdown completed' not in text:
                status = 'incomplete server shutdown'
            else:
                status = 'PASS'
        print(f'Railway {case} {status}', flush=True)
        failed |= status != 'PASS'
    if failed:
        raise SystemExit(1)


with tempfile.TemporaryDirectory(dir=output.parent) as work:
    package = Path(work) / output.name
    classes = Path(work) / 'classes'
    if plugin:
        classes.mkdir()
        compile_plugin(classes)
    with zipfile.ZipFile(package, 'w', compression=zipfile.ZIP_DEFLATED) as archive:
        for cls in sorted(classes.rglob('*.class')):
            archive.write(cls, cls.relative_to(classes))
        for path in sorted(source.rglob('*')):
            if path.is_file() and not path.name.startswith('.'):
                if path.suffix in ('.json', '.blockymodel', '.blockyanim', '.particlesystem', '.particlespawner'):
                    json.loads(path.read_text())
                if path.suffix == '.png' and 'Particles' in path.parts:
                    with path.open('rb') as image:
                        width, height = struct.unpack('>II', image.read(24)[16:])
                    if min(width, height) < 32 or width % 32 or height % 32:
                        raise ValueError(f'{path}: Hytale requires particle sizes in multiples of 32')
                archive.write(path, path.relative_to(source))
    if args.headless:
        test_railway_servers(package, Path(work) / 'tests')
    package.replace(output)
print(output)
if args.install:
    target = home / 'UserData/Mods'
    if not target.is_dir():
        parser.error('Set HYTALE_HOME to the Hytale directory containing UserData/Mods')
    with tempfile.TemporaryDirectory(dir=target) as tmp:
        staged = Path(tmp) / output.name
        shutil.copyfile(output, staged)
        staged.replace(target / output.name)
    print(target / output.name)
