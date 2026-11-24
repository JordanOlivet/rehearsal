"""Launches a NeoForge pack instance in place with Rehearsal (and the mods
under test), through portablemc with an offline session, and collects the
results of a JSON scenario.

    python -I scripts/neoforge_pack.py --scenario <json> [options]
    python -I scripts/neoforge_pack.py --inbox [options]     (commands through scripts/run-commands.sh)

The instance folder is the game directory, so its mods, configs and saves
are used as they are. For the run only, and put back afterwards (also on a
crash): Rehearsal's jar and each --mod in mods/ (the instance's own jar of
that mod moved aside), Iris's shader settings, options.txt's unattended
values (no pause on lost focus, no frame cap), and NeoForge's early loading
window turned off (it takes the focus before any mod runs). Uses
CurseForge's bundled Java 21 and the pack's heap: Mojang's JRE and a small
heap raised some packs' start crash rate.

Options:
  --instance <dir>     the pack instance (default: rehearsal.neoforgePack.dir in local.properties)
  --scenario <json>    a JSON scenario; the run ends with DONE or FAILED in --out
  --inbox              no scenario: the inbox only, driven by scripts/run-commands.sh on the instance
  --out <dir>          a scenario's results: Rehearsal's folder for this run (default runs/<time>_<label>);
                       the inbox mode uses <instance>/rehearsal
  --label <name>       names the default --out
  --mod <jar>          a mod under test (repeatable)
  --shader <zip|off>   Iris's pack for the run (default: as configured)
  --extension <class>  a Rehearsal extension class (repeatable)
  --window <mode>      minimized (default), background or normal
  --xmx <size>         heap (default 12288m)
  --resolution <WxH>   window size (default 1920x1080)
  --timeout <s>        kills the game after it (default 2400)
  --retries <n>        launches again after a crash before the first command ran (default 4)
"""
import argparse
import datetime
import glob
import json
import os
import shutil
import subprocess
import sys
import time
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent

SHADER_ERRORS = ['Failed to create shader rendering pipeline', 'The shaderpack failed to load',
                 'is not valid! Can\'t load it', 'Falling back to normal rendering', 'ShaderCompileException',
                 'error C']


def local_property(key):
    path = REPO / 'local.properties'
    if path.exists():
        for line in path.read_text(encoding='utf-8').splitlines():
            if line.strip().startswith(key + '='):
                return line.split('=', 1)[1].strip()
    return None


def edit_lines(path: Path, updates: dict, sep: str):
    lines = path.read_text(encoding='utf-8').splitlines() if path.exists() else []
    seen, out = set(), []
    for line in lines:
        key = line.split(sep, 1)[0].strip() if sep in line else None
        if key in updates:
            out.append(f'{key}{sep}{updates[key]}')
            seen.add(key)
        else:
            out.append(line)
    out += [f'{k}{sep}{v}' for k, v in updates.items() if k not in seen]
    path.write_text('\n'.join(out) + '\n', encoding='utf-8')


def mod_prefix(jar_name):
    parts = jar_name.split('-')
    for i, part in enumerate(parts):
        if part[:1].isdigit():
            return '-'.join(parts[:i]) + '-'
    return jar_name


def main() -> int:
    p = argparse.ArgumentParser(description='Launches a NeoForge pack instance with Rehearsal.')
    p.add_argument('--instance')
    p.add_argument('--scenario')
    p.add_argument('--inbox', action='store_true')
    p.add_argument('--out')
    p.add_argument('--label', default='run')
    p.add_argument('--mod', action='append', default=[])
    p.add_argument('--shader')
    p.add_argument('--extension', action='append', default=[])
    p.add_argument('--window', default='minimized', choices=['minimized', 'background', 'normal'])
    p.add_argument('--xmx', default='12288m')
    p.add_argument('--resolution', default='1920x1080')
    p.add_argument('--timeout', type=int, default=2400)
    p.add_argument('--retries', type=int, default=4)
    args = p.parse_args()
    if bool(args.scenario) == args.inbox:
        sys.exit('give --scenario <json> or --inbox')
    instance = Path(args.instance or local_property('rehearsal.neoforgePack.dir') or '')
    if not (instance / 'mods').is_dir():
        sys.exit('--instance, or rehearsal.neoforgePack.dir in local.properties, must name the instance folder')
    manifest = json.loads((instance / 'minecraftinstance.json').read_text(encoding='utf-8'))
    loader = manifest['baseModLoader']['name']
    neoforge = loader.split('-', 1)[1]  # neoforge-21.1.248 -> 21.1.248
    # Rehearsal's jar for the instance's Minecraft version: output/ holds one per version,
    # and the newest by date is whichever version the last build ended with.
    game = manifest['baseModLoader'].get('minecraftVersion') or manifest['gameVersion']
    jars = sorted(glob.glob(str(REPO / 'output' / f'rehearsal-neoforge-{game}-*.jar')), key=os.path.getmtime)
    if not jars:
        sys.exit(f'no rehearsal-neoforge-{game}-*.jar in output/: gradlew build first')
    stamp = datetime.datetime.now().strftime('%Y%m%d_%H%M%S')
    out = Path(args.out) if args.out else REPO / 'runs' / f'{stamp}_{args.label}'
    out.mkdir(parents=True, exist_ok=True)
    out = out.resolve()

    iris = instance / 'config' / 'iris.properties'
    options = instance / 'options.txt'
    fml = instance / 'config' / 'fml.toml'
    backups = {path: path.read_bytes() if path.exists() else None for path in (iris, options, fml)}
    aside = instance / '.rehearsal-aside'
    added = []
    try:
        if args.shader == 'off':
            edit_lines(iris, {'enableShaders': 'false'}, '=')
        elif args.shader:
            if not (instance / 'shaderpacks' / args.shader).exists():
                print(f'shader pack not found: {args.shader}', file=sys.stderr)
                return 2
            edit_lines(iris, {'enableShaders': 'true', 'shaderPack': args.shader}, '=')
        edit_lines(options, {'pauseOnLostFocus': 'false', 'onboardAccessibility': 'false', 'maxFps': '260'}, ':')
        edit_lines(fml, {'earlyWindowControl': 'false'}, ' = ')
        aside.mkdir(exist_ok=True)
        for jar in args.mod:
            prefix = mod_prefix(os.path.basename(jar))
            for own in (instance / 'mods').glob(prefix + '*.jar'):
                shutil.move(str(own), aside / own.name)
        for jar in [jars[-1], *args.mod]:
            target = instance / 'mods' / os.path.basename(jar)
            shutil.copy2(jar, target)
            added.append(target)

        jvm = [f'-Xms256m', f'-Xmx{args.xmx}', '-Dfml.ignoreInvalidMinecraftCertificates=true',
               '-Dfml.ignorePatchDiscrepancies=true', '-Drehearsal=true']
        if args.scenario:
            # The inbox mode keeps <instance>/rehearsal, where scripts/run-commands.sh looks.
            jvm.append(f'-Drehearsal.dir={out}')
        if args.window != 'normal':
            jvm.append(f'-Drehearsal.window={args.window}')
        if args.extension:
            jvm.append('-Drehearsal.extensions=' + ','.join(args.extension))
        if args.scenario:
            jvm.append('-Drehearsal.scenario=' + str(Path(args.scenario).resolve()))
        # portablemc 5 rewrote its command line: pinned to the 4 series this script speaks.
        cmd = ['uvx', '--from', 'portablemc<5', 'portablemc', '--work-dir', str(instance), 'start', f'neoforge:{neoforge}',
               '-u', 'Rehearsal', '--resolution', args.resolution]
        java = instance.parent.parent / 'Install' / 'java' / 'Jre_21' / 'bin' / 'javaw.exe'
        if java.exists():
            cmd += ['--jvm', str(java)]
        cmd += ['--jvm-args', ' '.join(jvm)]

        latest = instance / 'logs' / 'latest.log'
        ok = False
        for attempt in range(1, args.retries + 2):
            if attempt > 1:
                print(f'retry {attempt - 1}/{args.retries} after a crash at start')
            print('launching:', ' '.join(cmd))
            start = time.time()
            proc = subprocess.Popen(cmd)
            try:
                proc.wait(timeout=args.timeout)
            except subprocess.TimeoutExpired:
                print('timeout: the game is killed', file=sys.stderr)
                proc.kill()
                proc.wait()
            print(f'game ended after {int(time.time() - start)} s')
            if latest.exists():
                shutil.copy2(latest, out / 'latest.log')
            ok = (out / 'DONE').exists() if args.scenario else proc.returncode == 0
            if ok or not args.scenario:
                break
            text = latest.read_text(encoding='utf-8', errors='replace') if latest.exists() else ''
            reached = '"cmd":' in ((out / 'outbox.jsonl').read_text(encoding='utf-8', errors='replace')
                                   if (out / 'outbox.jsonl').exists() else '')
            crashed = 'Game crashed!' in text or 'Preparing crash report' in text
            if reached or not crashed:
                break
    finally:
        for target in added:
            target.unlink(missing_ok=True)
        if aside.exists():
            for own in aside.glob('*.jar'):
                shutil.move(str(own), instance / 'mods' / own.name)
            aside.rmdir()
        for path, content in backups.items():
            if content is None:
                path.unlink(missing_ok=True)
            else:
                path.write_bytes(content)

    shader_ok = True
    log = out / 'latest.log'
    if args.shader and args.shader != 'off' and log.exists():
        hits = [l for l in log.read_text(encoding='utf-8', errors='replace').splitlines()
                if any(s in l for s in SHADER_ERRORS)]
        if hits:
            shader_ok = False
            (out / 'shader_errors.txt').write_text('\n'.join(hits), encoding='utf-8')
            print(f'the shader pack failed to load: {len(hits)} lines in shader_errors.txt')
    print(f"{'OK' if ok else 'FAILED'}: results in {out}")
    return 0 if ok and shader_ok else 1


if __name__ == '__main__':
    sys.exit(main())
