"""Starts a Fabric pack instance in production, as CurseForge launches it,
with Rehearsal and the mods under test, in a run dir of its own: the
instance is only read.

    python -I scripts/fabric_pack.py --run-dir <dir> [options]

The real Fabric Loader runs on the vanilla jar: the version files and
libraries of the CurseForge install beside the instance
(<curseforge>/minecraft/Install), the instance's mods (each --mod replaces
the instance's jar of the same mod), its configs, shader and resource packs
copied once into the run dir (or those of --prepared), options.txt kept
from one run to the next. Java 21 comes from REHEARSAL_JAVA21 or the first
Adoptium JDK 21 found. Pair it with scripts/run-commands.sh on the same run
dir, or pass --scenario.

Options:
  --instance <dir>     the pack instance (default: rehearsal.fabricPack.dir in local.properties)
  --run-dir <dir>      where the game runs (created; its mods/ is rebuilt every launch)
  --prepared <dir>     configs, shaderpacks, resourcepacks and options.txt from there, not the instance
  --mod <jar>          a mod under test (repeatable); replaces the instance's jar of that mod
  --without <prefix>   leaves out the instance's jars whose name starts with it (repeatable)
  --extra-mods <dir>   adds that folder's jars (mods the pack lacks for a test)
  --world <dir>        a template save copied fresh into saves/ (named after its folder)
  --quickplay <save>   opens that save at launch
  --shader <zip|none>  Iris's pack for the run (default: as the config has it)
  --extension <class>  a Rehearsal extension class (repeatable)
  --scenario <json>    a JSON scenario run at launch (writes DONE or FAILED)
  --window <mode>      minimized (default), background or normal
  --xmx <size>         heap (default 8G)
  --jvm-arg=<arg>      an extra JVM argument (repeatable; the = form, as it starts with -)
  --log <file>         the launcher's own output (default <run dir>/launch.log)
  --no-rehearsal       a baseline run without Rehearsal (no inbox, the window as the game opens it)
"""
import argparse
import glob
import json
import os
import shutil
import subprocess
import sys

REPO = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))


def local_property(key):
    path = os.path.join(REPO, 'local.properties')
    if os.path.exists(path):
        with open(path, encoding='utf-8') as f:
            for line in f:
                if line.strip().startswith(key + '='):
                    return line.split('=', 1)[1].strip()
    return None


def java21():
    java = os.environ.get('REHEARSAL_JAVA21') or next(iter(sorted(
        glob.glob(r'C:/Program Files/Eclipse Adoptium/jdk-21*/bin/java.exe'))), None)
    if java is None:
        sys.exit('no Java 21: set REHEARSAL_JAVA21 to its java.exe')
    return java


def rehearsal_jar(game):
    """Rehearsal's jar for the instance's Minecraft version: output/ holds one per version,
    and the newest by date is whichever version the last build ended with."""
    jars = glob.glob(os.path.join(REPO, 'output', f'rehearsal-fabric-{game}-*.jar'))
    if not jars:
        sys.exit(f'no rehearsal-fabric-{game}-*.jar in output/: gradlew build first')
    return max(jars, key=os.path.getmtime)


def mod_prefix(jar_name):
    """The name before the version: farfield-fabric-1.21.1-0.2.1.jar -> farfield-fabric-."""
    parts = jar_name.split('-')
    for i, part in enumerate(parts):
        if part[:1].isdigit():
            return '-'.join(parts[:i]) + '-'
    return jar_name


def loader_version(instance):
    with open(os.path.join(instance, 'minecraftinstance.json'), encoding='utf-8') as f:
        name = json.load(f)['baseModLoader']['name']  # fabric-0.19.5-1.21.1
    loader, game = name.split('-')[1], name.split('-')[2]
    return f'fabric-loader-{loader}-{game}', game


def allowed(lib):
    ok = not lib.get('rules')
    for r in lib.get('rules', []):
        if r.get('os') is None or r['os'].get('name') == 'windows':
            ok = r['action'] == 'allow'
    return ok


def lib_path(lib):
    art = lib.get('downloads', {}).get('artifact')
    if art and art.get('path'):
        return art['path']
    group, name, version = lib['name'].split(':')[:3]
    return f"{group.replace('.', '/')}/{name}/{version}/{name}-{version}.jar"


def prepare(args, instance, game):
    run = args.run_dir
    mods = os.path.join(run, 'mods')
    os.makedirs(mods, exist_ok=True)
    for f in os.listdir(mods):
        os.remove(os.path.join(mods, f))
    under_test = [os.path.abspath(j) for j in args.mod]
    replaced = tuple(mod_prefix(os.path.basename(j)) for j in under_test)
    left_out = tuple(args.without) + replaced + ('CrashAssistant-', 'rehearsal-')
    for f in os.listdir(os.path.join(instance, 'mods')):
        if f.endswith('.jar') and not f.startswith(left_out):
            shutil.copy2(os.path.join(instance, 'mods', f), mods)
    added = []
    if not args.no_rehearsal:
        added.append(rehearsal_jar(game))
    added += under_test
    if args.extra_mods:
        added += [os.path.join(args.extra_mods, f) for f in os.listdir(args.extra_mods) if f.endswith('.jar')]
    for jar in added:
        shutil.copy2(jar, mods)
    source = args.prepared or instance
    for folder in ('config', 'shaderpacks', 'resourcepacks'):
        if os.path.isdir(os.path.join(source, folder)):
            shutil.copytree(os.path.join(source, folder), os.path.join(run, folder), dirs_exist_ok=True)
    if not os.path.exists(os.path.join(run, 'options.txt')) and os.path.exists(os.path.join(source, 'options.txt')):
        shutil.copy2(os.path.join(source, 'options.txt'), os.path.join(run, 'options.txt'))
    props = os.path.join(run, 'config', 'iris.properties')
    if args.shader and os.path.exists(props):
        lines = open(props, encoding='utf-8').read().splitlines()
        on = 'false' if args.shader == 'none' else 'true'
        lines = [('shaderPack=' + args.shader) if l.startswith('shaderPack=') and args.shader != 'none'
                 else ('enableShaders=' + on) if l.startswith('enableShaders=') else l for l in lines]
        open(props, 'w', encoding='utf-8', newline='\n').write('\n'.join(lines) + '\n')
    if args.world:
        world = os.path.join(run, 'saves', os.path.basename(os.path.normpath(args.world)))
        shutil.rmtree(world, ignore_errors=True)
        shutil.copytree(args.world, world)
    return [os.path.basename(j) for j in added]


def command(args, instance, version, game):
    install = os.path.join(os.path.dirname(os.path.dirname(instance)), 'Install')
    fabric = json.load(open(os.path.join(install, 'versions', version, version + '.json')))
    vanilla = json.load(open(os.path.join(install, 'versions', game, game + '.json')))
    cp = []
    for lib in fabric['libraries'] + vanilla['libraries']:
        p = os.path.join(install, 'libraries', lib_path(lib))
        if allowed(lib) and os.path.exists(p) and p not in cp:
            cp.append(p)
    cp.append(os.path.join(install, 'versions', game, game + '.jar'))
    natives = os.path.join(args.run_dir, 'natives')
    os.makedirs(natives, exist_ok=True)
    jvm = [f'-Xmx{args.xmx}', *args.jvm_arg,
           f'-Djava.library.path={natives}', f'-Djna.tmpdir={natives}',
           f'-Dorg.lwjgl.system.SharedLibraryExtractPath={natives}', f'-Dio.netty.native.workdir={natives}',
           '-DFabricMcEmu= net.minecraft.client.main.Main ']
    if not args.no_rehearsal:
        jvm.append('-Drehearsal=true')
        if args.window != 'normal':
            jvm.append(f'-Drehearsal.window={args.window}')
        if args.extension:
            jvm.append('-Drehearsal.extensions=' + ','.join(args.extension))
        if args.scenario:
            jvm.append('-Drehearsal.scenario=' + os.path.abspath(args.scenario))
    game_args = ['--username', 'Dev', '--version', version, '--gameDir', args.run_dir,
                 '--assetsDir', os.path.join(install, 'assets'), '--assetIndex', vanilla['assetIndex']['id'],
                 '--uuid', '380df991f603344ca090369bad2a924a', '--accessToken', '0', '--userType', 'legacy',
                 '--versionType', 'release']
    if args.quickplay:
        game_args += ['--quickPlaySingleplayer', args.quickplay]
    return [java21(), *jvm, '-cp', os.pathsep.join(cp), fabric['mainClass'], *game_args]


def main():
    p = argparse.ArgumentParser(description='Starts a Fabric pack instance with Rehearsal.')
    p.add_argument('--instance')
    p.add_argument('--run-dir', required=True)
    p.add_argument('--prepared')
    p.add_argument('--mod', action='append', default=[])
    p.add_argument('--without', action='append', default=[])
    p.add_argument('--extra-mods')
    p.add_argument('--world')
    p.add_argument('--quickplay')
    p.add_argument('--shader')
    p.add_argument('--extension', action='append', default=[])
    p.add_argument('--scenario')
    p.add_argument('--window', default='minimized', choices=['minimized', 'background', 'normal'])
    p.add_argument('--xmx', default='8G')
    p.add_argument('--jvm-arg', action='append', default=[])
    p.add_argument('--log')
    p.add_argument('--no-rehearsal', action='store_true')
    args = p.parse_args()
    instance = args.instance or local_property('rehearsal.fabricPack.dir')
    if not instance:
        sys.exit('--instance, or rehearsal.fabricPack.dir in local.properties')
    args.run_dir = os.path.abspath(args.run_dir)
    os.makedirs(args.run_dir, exist_ok=True)
    version, game = loader_version(instance)
    added = prepare(args, instance, game)
    log = args.log or os.path.join(args.run_dir, 'launch.log')
    with open(log, 'w', encoding='utf-8') as out:
        out.write(f'{version}, added {", ".join(added) or "nothing"}, shader pack {args.shader or "as configured"}\n')
        out.flush()
        code = subprocess.call(command(args, instance, version, game), cwd=args.run_dir, stdout=out,
                               stderr=subprocess.STDOUT)
        out.write(f'\nexit {code}\n')
    sys.exit(code)


if __name__ == '__main__':
    main()
