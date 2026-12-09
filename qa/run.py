from pathlib import Path
import hashlib
import io
import json
import os
import shutil
import struct
import subprocess
import sys
import time
import urllib.request
import zipfile
import zlib

ROOT = Path(__file__).resolve().parent
META = Path(os.environ.get('HOTKEY_WHEEL_META', str(Path.home() / '.local/share/ModrinthApp/meta')))
CACHE = Path.home() / '.gradle/caches/modules-2/files-2.1'
MINECRAFT = '26.4'
LOADER = '0.20.1'
FABRIC_API = os.environ.get('HOTKEY_WHEEL_FABRIC_API_VERSION', '0.169.2+26.4')
# The Vanilla++ suite (retired), Blocktone (not ported), Tool Pouch and Polymer (no 26.4 builds) have no 26.4
# profiles; their fixtures stay in qa/ and switch their checks off when those mods are absent.
INTEGRATED = '--integrated' in sys.argv
# The Vanilla+ Features profile joins separate dedicated servers (see test_server.py), one per pass: one with
# Vanilla+ Features at HOTKEY_WHEEL_QA_SERVER, or one without it at HOTKEY_WHEEL_QA_PLAIN_SERVER. --vpf-client also
# puts Vanilla+ Features on this client, so both mods share its payload types; --sorted adds Sorted alone.
VPF = '--vpf' in sys.argv
VPF_CLIENT = '--vpf-client' in sys.argv
SORTED = '--sorted' in sys.argv
# The low power lane (client_slot.sh --light): a 2 GB heap, short render and simulation distances and a small
# window. HOTKEY_WHEEL_QA_SIZE (for example 1920x1080) sets the window for picture runs in the ordinary lane.
LIGHT = '--light' in sys.argv or os.environ.get('CLIENT_SLOT_LIGHT') == '1'
SIZE = os.environ.get('HOTKEY_WHEEL_QA_SIZE', '854x480' if LIGHT else '1280x800')
WIDTH, HEIGHT = (int(side) for side in SIZE.split('x'))
# Vulkan is 26.4's default and the owner's; HOTKEY_WHEEL_QA_API=opengl checks the other backend.
GRAPHICS_API = os.environ.get('HOTKEY_WHEEL_QA_API', 'vulkan')
if VPF and INTEGRATED:
    raise SystemExit('The Vanilla+ Features profile keeps the client small; add --sorted rather than an integrated profile.')
# The supported Buildprint release, and Sorted, which Hotkey Wheel detects. Both are original developer releases,
# taken from their Modrinth files and checked against the SHA-512 Modrinth publishes.
CURRENT_BUILDPRINT = os.environ.get('HOTKEY_WHEEL_BUILDPRINT_VERSION', '0.2.0+26.4')
BUILDPRINT_VERSION = CURRENT_BUILDPRINT
UPSTREAM = json.loads((ROOT / 'upstream-inputs.json').read_text())['runtime']
WORKSPACE = ROOT.parents[2]
# Resolved, because the game runs with its own folder as the working directory.
RUN = Path(os.environ.get('HOTKEY_WHEEL_QA_RUN_ROOT', str(ROOT / ('vpf-shared' if VPF_CLIENT else 'vpf' if VPF else 'integrated' if INTEGRATED else 'minimal')))).resolve()
RUN.mkdir(parents=True, exist_ok=True)
GAME = RUN / 'game'
MODS = GAME / 'mods'
# Mod settings saved by an earlier run, such as Buildprint's remembered camera mode, must not leak into this one.
if (GAME / 'config').exists():
    shutil.rmtree(GAME / 'config')
MODS.mkdir(parents=True, exist_ok=True)
for old in MODS.glob('*.jar'):
    old.unlink()


def cached(group, name, version):
    return next((CACHE / group / name / version).glob(f'*/{name}-{version}.jar'))


def upstream(name, fallback):
    """An original developer release named in upstream-inputs.json, refused unless it matches Modrinth's SHA-512.
    Without a local copy it is downloaded once from Modrinth into qa/deps/."""
    record = UPSTREAM[name]
    source = Path(os.environ.get(record['override'], str(fallback)))
    if not source.is_file() and record.get('url'):
        source = ROOT / 'deps' / record['file']
        if not source.is_file():
            source.parent.mkdir(exist_ok=True)
            with urllib.request.urlopen(record['url'], timeout=60) as response:
                data = response.read()
            if hashlib.sha512(data).hexdigest() != record['sha512']:
                raise SystemExit(f'The download of {name} {record["version"]} does not match its published SHA-512')
            source.write_bytes(data)
    if not source.is_file():
        raise SystemExit(f'Missing {name} {record["version"]}: {source}')
    if hashlib.sha512(source.read_bytes()).hexdigest() != record['sha512']:
        raise SystemExit(f'{source} is not the published {name} {record["version"]}')
    shutil.copy2(source, MODS / record['file'])
    return MODS / record['file']


shutil.copy2(cached('net.fabricmc.fabric-api', 'fabric-api', FABRIC_API), MODS / f'fabric-api-{FABRIC_API}.jar')
if INTEGRATED or SORTED:
    upstream('sorted', ROOT / 'deps' / UPSTREAM['sorted']['file'])
VPF_VERSION = None
if VPF_CLIENT:
    releases = WORKSPACE / 'Builds/Minecraft/Vanilla+ Features/Main Plugin'
    newest = max((folder for folder in releases.iterdir() if folder.name.endswith('+' + MINECRAFT)),
                 key=lambda folder: [int(part) for part in folder.name.split('+')[0].split('.')])
    source = Path(os.environ.get('HOTKEY_WHEEL_VPF_JAR', str(newest / f'vanilla-plus-features-{newest.name}.jar')))
    with zipfile.ZipFile(source) as archive:
        metadata = json.loads(archive.read('fabric.mod.json'))
    if metadata['id'] != 'vanilla_plus_features':
        raise SystemExit(f'Unexpected Vanilla+ Features mod ID: {metadata["id"]}')
    VPF_VERSION = metadata['version']
    shutil.copy2(source, MODS / source.name)
if INTEGRATED:
    buildprint = upstream('buildprint', cached('maven.modrinth', 'buildprint', UPSTREAM['buildprint']['modrinth_version_id']))
    with zipfile.ZipFile(buildprint) as archive:
        metadata = json.loads(archive.read('fabric.mod.json'))
    if metadata['id'] != 'buildprint':
        raise SystemExit(f'Unexpected Buildprint mod ID: {metadata["id"]}')
    BUILDPRINT_VERSION = metadata['version']
version = next(line.split('=', 1)[1].strip() for line in (ROOT.parent / 'gradle.properties').read_text().splitlines()
               if line.startswith('mod_version='))
addon = Path(os.environ.get('HOTKEY_WHEEL_JAR', str(ROOT.parent / 'build/libs' / f'hotkey-wheel-{version}.jar')))
with zipfile.ZipFile(addon) as archive:
    wheel_metadata = json.loads(archive.read('fabric.mod.json'))
if wheel_metadata['id'] != 'hotkey_wheel':
    raise SystemExit('Focused wheel override must be a Hotkey Wheel JAR')
shutil.copy2(addon, MODS / addon.name)
# The client gametest module is published separately; use the build that matches the profile's Fabric API.
fabric_pom = next((CACHE / 'net.fabricmc.fabric-api/fabric-api' / FABRIC_API).glob('*/*.pom'), None)
if fabric_pom is None:
    raise SystemExit(f'Resolve Fabric API {FABRIC_API} with Gradle before running QA')
pom = fabric_pom.read_text()
gametest_version = pom.split('<artifactId>fabric-client-gametest-api-v1</artifactId>', 1)[1].split('<version>', 1)[1].split('</version>', 1)[0]
gametest = next((CACHE / 'net.fabricmc.fabric-api/fabric-client-gametest-api-v1' / gametest_version).glob('*/*.jar'))
shutil.copy2(gametest, MODS / gametest.name)
info = json.loads((META / f'versions/{MINECRAFT}-{LOADER}/{MINECRAFT}-{LOADER}.json').read_text())
classpath = [META / f'versions/{MINECRAFT}/{MINECRAFT}.jar']
for library in info['libraries']:
    path = library.get('downloads', {}).get('artifact', {}).get('path')
    if path:
        artifact = META / 'libraries' / path
    else:
        group, name, version = library['name'].split(':')[:3]
        artifact = META / 'libraries' / group.replace('.', '/') / name / version / f'{name}-{version}.jar'
    if artifact.is_file() and '-natives-' not in artifact.name:
        classpath.append(artifact)
dependencies = RUN / 'dependencies'
if dependencies.exists():
    shutil.rmtree(dependencies)
dependencies.mkdir()
archives = list(MODS.glob('*.jar'))
while archives:
    source = archives.pop()
    with zipfile.ZipFile(source) as archive:
        for name in archive.namelist():
            if name.startswith('META-INF/jars/') and name.endswith('.jar'):
                data = archive.read(name)
                destination = dependencies / (hashlib.sha256(data).hexdigest()[:16] + '-' + Path(name).name)
                if destination.exists():
                    if destination.read_bytes() != data:
                        raise SystemExit(f'Conflicting bundled dependency: {destination.name}')
                    continue
                destination.write_bytes(data)
                archives.append(destination)
classes = RUN / 'classes'
if classes.exists():
    shutil.rmtree(classes)
classes.mkdir()
compilepath = classpath + [gametest, addon] + list(dependencies.glob('*.jar')) + list(MODS.glob('*.jar'))
compiler = Path(os.environ.get('HOTKEY_WHEEL_JDK', os.environ.get('JAVA_HOME', '/usr/lib/jvm/java-25-openjdk'))) / 'bin/javac'
if not compiler.is_file():
    compiler = next((Path.home() / '.gradle/jdks').glob('*25*/bin/javac'), None)
if compiler is None or not compiler.is_file():
    raise SystemExit('Set HOTKEY_WHEEL_JDK to a complete Java 25 JDK.')
test_names = ['WheelClientTest', 'KeyManagementTest']
if INTEGRATED:
    test_names += ['BuildprintMenuTest', 'SideMouseEditorTest']
    # Joins a dedicated server started in the same JVM, which needs more than the light lane's heap.
    if not LIGHT:
        test_names.append('ServerCameraChoiceTest')
# Every profile moves slots and opens mod settings; without Mod Menu the latter checks the unavailable slot.
test_names += ['MoveSlotTest', 'ModSettingsTest', 'IconPickerTest', 'ControlFolderTest', 'EditorLayoutTest', 'LayoutScaleTest',
               'LookTest', 'ElytraFlightTest']
# Settings files written by earlier releases' own JARs (UpgradeSourceTest), loaded by this one.
UPGRADE_DIR = os.environ.get('HOTKEY_WHEEL_QA_UPGRADE_DIR')
if UPGRADE_DIR:
    test_names.append('UpgradeTest')
# Runs last and restores the keys and settings it changes; it covers whichever integrations the profile has.
test_names.append('FolderWheelTest')
# A second game that loads the settings and keys IconPickerTest left in an earlier run's restart/ folder.
# Give it its own HOTKEY_WHEEL_QA_RUN_ROOT so the earlier run's reports stay as they are.
RESTART_FROM = os.environ.get('HOTKEY_WHEEL_QA_RESTART_FROM')
RESTART = RESTART_FROM is not None
if RESTART:
    test_names = ['RestartTest']
if VPF:
    # The elytra switch needs a server it can glide on, so it runs in the pass with Vanilla+ Features.
    test_names = ['ContainerActionsTest', 'CarriedContainersClientTest'] + (['ElytraFlightTest'] if os.environ.get('HOTKEY_WHEEL_QA_SERVER') else [])
if os.environ.get('HOTKEY_WHEEL_QA_TESTS'):
    test_names = os.environ['HOTKEY_WHEEL_QA_TESTS'].split(',')
    if any(not name.isidentifier() or not (ROOT / (name + '.java')).is_file() for name in test_names):
        raise SystemExit('Unknown focused QA fixture')
# Sorted's first-run guide would open over the fixtures' screens; this marks it seen before they start.
if INTEGRATED or SORTED:
    test_names.insert(0, 'QaSetupTest')
executed = RUN / 'executed-source'
executed.mkdir(exist_ok=True)
source_audit = []
for source in [Path(__file__), *(ROOT / (name + '.java') for name in test_names)]:
    destination = executed / source.name
    shutil.copy2(source, destination)
    source_audit.append({'file': source.name, 'sha256': hashlib.sha256(destination.read_bytes()).hexdigest()})
(RUN / 'executed-source.json').write_text(json.dumps(source_audit, indent=2))
subprocess.run([str(compiler), '--release', '25',
                '-proc:none', '-cp', os.pathsep.join(map(str, compilepath)), '-d', str(classes),
                *(str(ROOT / (name + '.java')) for name in test_names)], check=True)
with zipfile.ZipFile(MODS / 'hotkey-wheel-qa.jar', 'w', zipfile.ZIP_DEFLATED) as archive:
    archive.writestr('fabric.mod.json', json.dumps({
        'schemaVersion': 1, 'id': 'hotkey_wheel_qa', 'version': '1', 'environment': 'client',
        'entrypoints': {'fabric-client-gametest': ['com.thenathe.hotkeywheel.qa.' + name for name in test_names]},
        'depends': {'fabric-client-gametest-api-v1': '*', 'hotkey_wheel': '*'}}))
    for source in classes.rglob('*.class'):
        archive.write(source, source.relative_to(classes))
# 5 is the lowest simulation distance the client accepts; it rejects 4 and falls back to its default of 12.
(GAME / 'options.txt').write_text('onboardAccessibility:false\nrenderDistance:2\nsimulationDistance:5\n'
                                  'guiScale:2\ntutorialStep:none\nmaxFps:60\npauseOnLostFocus:false\nfullscreen:false\n'
                                  f'preferredGraphicsBackend:"{GRAPHICS_API}"\n')
if RESTART:
    saved = Path(RESTART_FROM) / 'restart'
    if not (saved / 'hotkey-wheel.json').is_file():
        raise SystemExit('Run the profile first; IconPickerTest leaves the settings for the restart in restart/')
    if saved.resolve() != (RUN / 'restart').resolve():
        shutil.copytree(saved, RUN / 'restart', dirs_exist_ok=True)
    (GAME / 'config').mkdir(parents=True, exist_ok=True)
    shutil.copy2(saved / 'hotkey-wheel.json', GAME / 'config/hotkey-wheel.json')


def png(width, height, pixel):
    raw = b''.join(b'\x00' + b''.join(bytes(pixel(x, y)) for x in range(width)) for y in range(height))

    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data) & 0xffffffff)

    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b''))


def huge_png_header():
    # A real PNG header for a 9000 by 9000 picture; the mod must refuse it before decoding anything.
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data) & 0xffffffff)
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 9000, 9000, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(b'\x00' * 4096)) + chunk(b'IEND', b''))


# Small client mods whose declared icons are hard to use, for IconPickerTest and RestartTest.
for old in MODS.glob('hkwqa-*.jar'):
    old.unlink()
if 'IconPickerTest' in test_names or 'RestartTest' in test_names:
    icon_fixtures = {
        'hkwqa_wide_icon': ('QA icon wide', 'assets/hkwqa/icon.png',
                            png(48, 24, lambda x, y: (40, 120, 220, 255) if 8 <= y < 16 else (240, 170, 60, 255))),
        'hkwqa_broken_icon': ('QA icon broken', 'assets/hkwqa/icon.png', b'This is not a PNG file.'),
        'hkwqa_huge_icon': ('QA icon huge', 'assets/hkwqa/icon.png', huge_png_header()),
        'hkwqa_missing_icon': ('QA icon missing', 'assets/hkwqa/absent.png', None),
        'hkwqa_no_icon': ('QA no icon', None, None),
    }
    for mod_id, (name, icon_path, data) in icon_fixtures.items():
        metadata = {'schemaVersion': 1, 'id': mod_id, 'version': '1', 'name': name, 'environment': 'client'}
        if icon_path:
            metadata['icon'] = icon_path
        with zipfile.ZipFile(MODS / f'hkwqa-{mod_id}.jar', 'w') as archive:
            archive.writestr('fabric.mod.json', json.dumps(metadata))
            if data is not None:
                archive.writestr(icon_path, data)
if 'ServerCameraChoiceTest' in test_names:
    # The in-process dedicated server needs an accepted EULA, as in the workspace's other local test servers.
    (GAME / 'eula.txt').write_text('eula=true\n')
    if (GAME / 'world').exists():
        shutil.rmtree(GAME / 'world')
(RUN / 'results.json').unlink(missing_ok=True)
(RUN / 'callback-order.json').unlink(missing_ok=True)
if (GAME / '.mixin.out').exists():
    shutil.rmtree(GAME / '.mixin.out')
for name in ['key-management-results.json', 'buildprint-menu-results.json', 'toolpouch-results.json', 'brbr-integration-results.json',
             'side-mouse-editor-results.json', 'server-camera-results.json', 'toolpouch-toggle-results.json', 'folder-results.json',
             'downgrade-results.json', 'move-slot-results.json', 'mod-settings-results.json', 'icon-results.json',
             'control-folder-results.json', 'editor-layout-results.json', 'upgrade-results.json', 'upgrade-source-results.json',
             'restart-results.json', 'layout-scale-results.json', 'container-actions-results.json', 'elytra-results.json',
             'look-results.json', 'carried-containers-results.json']:
    (RUN / name).unlink(missing_ok=True)


def install_native(path, data):
    """Writes a native library without touching a copy another client has loaded: rewriting the file in place
    crashed a client started seconds earlier, so an unchanged file is left alone and a changed one is swapped in
    under the same name."""
    if path.exists() and path.read_bytes() == data:
        return
    partial = path.with_name(f'{path.name}.{os.getpid()}.part')
    partial.write_bytes(data)
    os.replace(partial, path)


def extract_natives():
    """Unpacks the Linux x64 natives listed for this Minecraft version into one folder all runs share."""
    target = ROOT / f'natives-{MINECRAFT}'
    target.mkdir(exist_ok=True)
    version = json.loads((META / f'versions/{MINECRAFT}/{MINECRAFT}.json').read_text())
    for library in version['libraries']:
        path = library.get('downloads', {}).get('artifact', {}).get('path', '')
        if not path.endswith('-natives-linux.jar'):
            continue
        with zipfile.ZipFile(META / 'libraries' / path) as archive:
            for name in archive.namelist():
                if name.endswith('.so') and not name.startswith('META-INF/') and 'arm' not in name:
                    install_native(target / Path(name).name, archive.read(name))
    return target


natives = extract_natives()
heap = '-Xmx3G' if 'ServerCameraChoiceTest' in test_names else '-Xmx2G'
command = [str(compiler.parent / 'java'), heap, '-XX:ActiveProcessorCount=4',
           f'-Dorg.lwjgl.librarypath={natives}', f'-Djava.library.path={natives}',
           '-Dfabric.client.gametest', '-Dfabric.client.gametest.timeout=2400',
           '-Dwheel.qa.root=' + str(RUN), '-Dwheel.qa.blocktone=false',
           '-Dwheel.qa.upgrade=' + (UPGRADE_DIR or ''),
           '-Dwheel.qa.server=' + (os.environ.get('HOTKEY_WHEEL_QA_SERVER', '') if VPF else ''),
           '-Dwheel.qa.plain_server=' + (os.environ.get('HOTKEY_WHEEL_QA_PLAIN_SERVER', '') if VPF else ''),
           # The Vanilla+ Features release the fixtures talk to: the dedicated server's, or this client's in singleplayer.
           '-Dwheel.qa.vanilla_plus.version=' + (os.environ.get('HOTKEY_WHEEL_QA_SERVER_VPF_VERSION', '') or VPF_VERSION or '' if VPF else ''),
           '-Dfabric.log.disableAnsi=true',
           '-cp', os.pathsep.join(map(str, dict.fromkeys(classpath))), 'net.fabricmc.loader.impl.launch.knot.KnotClient',
           '--gameDir', str(GAME), '--version', MINECRAFT, '--username', 'WheelQA', '--accessToken', '0',
           '--assetsDir', str(META / 'assets'), '--assetIndex', info['assetIndex']['id'],
           '--width', str(WIDTH), '--height', str(HEIGHT)]
if os.environ.get('HOTKEY_WHEEL_QA_EXPORT') == 'true':
    command.insert(1, '-Dmixin.debug.export=true')
(RUN / 'provenance.json').write_text(json.dumps({
    'minecraft': MINECRAFT, 'loader': LOADER, 'fabric_api': FABRIC_API, 'graphics_api': GRAPHICS_API,
    'window': SIZE, 'light_lane': LIGHT, 'integrated': INTEGRATED,
    'buildprint': BUILDPRINT_VERSION if INTEGRATED else None,
    'vanilla_plus_features_client': VPF_VERSION, 'sorted': INTEGRATED or SORTED,
    'servers': {'vanilla_plus_features': os.environ.get('HOTKEY_WHEEL_QA_SERVER'),
                'plain': os.environ.get('HOTKEY_WHEEL_QA_PLAIN_SERVER'),
                'vanilla_plus_features_version': os.environ.get('HOTKEY_WHEEL_QA_SERVER_VPF_VERSION')} if VPF else None,
    'wheel_version': wheel_metadata['version'], 'wheel_source': str(addon.resolve()),
    'tests': test_names, 'command': command,
    'mods': {source.name: hashlib.sha256(source.read_bytes()).hexdigest() for source in sorted(MODS.glob('*.jar'))}}, indent=2))
if '--prepare-only' in sys.argv:
    print('Prepared isolated QA profile:', RUN)
    raise SystemExit(0)


def free_display():
    # Start well above the displays other workspace runners pick (:90 and up) unless told otherwise.
    first = int(os.environ.get('HOTKEY_WHEEL_QA_DISPLAY_BASE', '150'))
    for number in range(first, first + 50):
        if not Path(f'/tmp/.X{number}-lock').exists() and not Path(f'/tmp/.X11-unix/X{number}').exists():
            return number
    raise SystemExit(f'No free X display between :{first} and :{first + 49}')


def start_xvfb():
    for _ in range(5):
        number = free_display()
        server = subprocess.Popen(['Xvfb', f':{number}', '-screen', '0', '1920x1080x24', '-nolisten', 'tcp'],
                                  stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        for _ in range(100):
            if server.poll() is not None or Path(f'/tmp/.X11-unix/X{number}').exists():
                break
            time.sleep(0.1)
        # Another runner may have taken the same number between the check and the start; try the next one.
        if server.poll() is None and Path(f'/tmp/.X11-unix/X{number}').exists():
            return number, server
        server.kill()
        server.wait()
    raise SystemExit('Xvfb did not start')


def client_environment(number):
    """X11 on the private Xvfb only. Minecraft 26.4 opens its window through SDL3, which prefers Wayland whenever
    the desktop's variables are present, so those are removed rather than overridden."""
    environment = {key: value for key, value in os.environ.items()
                   if key not in ('WAYLAND_DISPLAY', 'WAYLAND_SOCKET', 'EGL_PLATFORM', 'QT_QPA_PLATFORM', 'GDK_BACKEND',
                                  'SDL_VIDEODRIVER', 'SDL_VIDEO_DRIVER', 'XAUTHORITY', 'DISPLAY', 'XDG_RUNTIME_DIR')
                   and not key.startswith('QT_WAYLAND')}
    environment['DISPLAY'] = f':{number}'
    environment['XDG_SESSION_TYPE'] = 'x11'
    environment['SDL_VIDEO_DRIVER'] = 'x11'
    environment['SDL_VIDEODRIVER'] = 'x11'
    # SDL's GLX path cannot load Xvfb's Mesa GL; EGL works on Xvfb and on hardware displays.
    environment['SDL_VIDEO_FORCE_EGL'] = '1'
    # Xvfb has no DRI3, so Vulkan on the real GPU presents its frames through Mesa's software path instead.
    environment['MESA_VK_WSI_DEBUG'] = 'sw'
    # A private, empty runtime folder, so nothing can find the desktop compositor's socket in the user's one.
    runtime = RUN / 'xdg-runtime'
    if runtime.exists():
        shutil.rmtree(runtime)
    runtime.mkdir(mode=0o700)
    environment['XDG_RUNTIME_DIR'] = str(runtime)
    return environment


def desktop_entries(pid):
    """The client's own environment as the kernel sees it: any entry that could reach the desktop session."""
    entries = Path(f'/proc/{pid}/environ').read_bytes().split(b'\0')
    return [entry.decode(errors='replace') for entry in entries
            if entry.startswith((b'WAYLAND', b'EGL_PLATFORM')) or entry.startswith(b'XDG_RUNTIME_DIR=/run/user')]


display, xvfb = start_xvfb()
try:
    environment = client_environment(display)
    if any(key.startswith('WAYLAND') for key in environment) or environment['DISPLAY'] != f':{display}':
        raise SystemExit('Refusing to launch: the client environment could reach the desktop session')
    with (RUN / 'console.log').open('w') as log:
        process = subprocess.Popen(command, cwd=GAME, env=environment, stdout=log, stderr=subprocess.STDOUT)
        time.sleep(1)
        leaked = desktop_entries(process.pid) if process.poll() is None else ['client exited before the check']
        (RUN / 'display-check.json').write_text(json.dumps({
            'display': f':{display}', 'pid': process.pid, 'xdg_runtime_dir': environment['XDG_RUNTIME_DIR'],
            'desktop_entries': leaked}, indent=2))
        if leaked:
            process.kill()
            process.wait()
            raise SystemExit(f'Stopped the client: its environment could reach the desktop session: {leaked}')
        try:
            code = process.wait(timeout=int(os.environ.get('HOTKEY_WHEEL_QA_TIMEOUT', '900')))
        except subprocess.TimeoutExpired:
            process.terminate()
            process.wait(timeout=20)
            raise
finally:
    xvfb.terminate()
    xvfb.wait(timeout=30)
print('EXIT', code)


def handler_order(class_file, method):
    # Mixin inlines each @Inject handler as a call at the top of the target method; list them in call order.
    listing = subprocess.run([str(compiler.parent / 'javap'), '-c', '-p', str(class_file)],
                             check=True, capture_output=True, text=True).stdout
    callbacks = []
    inside = False
    for line in listing.splitlines():
        if line.strip().startswith(('public ', 'private ', 'protected ')) or line.strip().startswith(('void ', 'boolean ')):
            inside = f' {method}(' in line
            continue
        if inside and 'invoke' in line and 'handler$' in line:
            offset = int(line.split(':', 1)[0].strip())
            callbacks.append({'offset': offset, 'method': line.split('Method ', 1)[1].split(':', 1)[0].split('.')[-1]})
    return callbacks


exported = GAME / '.mixin.out/class/net/minecraft/client'
if os.environ.get('HOTKEY_WHEEL_QA_EXPORT') == 'true':
    if not (exported / 'MouseHandler.class').is_file() or not (exported / 'KeyboardHandler.class').is_file():
        raise SystemExit('Mixin export did not write the transformed input handlers')
    (RUN / 'callback-order.json').write_text(json.dumps({
        'transformed_mouse_handler_sha256': hashlib.sha256((exported / 'MouseHandler.class').read_bytes()).hexdigest(),
        'transformed_keyboard_handler_sha256': hashlib.sha256((exported / 'KeyboardHandler.class').read_bytes()).hexdigest(),
        'onButton_callbacks': handler_order(exported / 'MouseHandler.class', 'onButton'),
        'keyPress_callbacks': handler_order(exported / 'KeyboardHandler.class', 'keyPress'),
    }, indent=2))
console = (RUN / 'console.log').read_text()
print(console[-5000:])
# What the game itself says it drew with; a run asked for Vulkan that fell back to OpenGL is not a Vulkan run.
backend = next((line.split('Using graphics backend ', 1)[1].split(',', 1)[0] for line in console.splitlines()
                if 'Using graphics backend ' in line), None)
device = next((line.split('Using graphics device: ', 1)[1] for line in console.splitlines()
               if 'Using graphics device: ' in line), None)
(RUN / 'graphics.json').write_text(json.dumps({'requested': GRAPHICS_API, 'backend': backend, 'device': device}, indent=2))
print('Graphics backend:', backend, 'on', device)
if backend is None or backend.lower() != GRAPHICS_API.lower():
    raise SystemExit(f'Asked for {GRAPHICS_API}, but the game drew with {backend}')
report_names = {'WheelClientTest': 'results.json', 'KeyManagementTest': 'key-management-results.json',
                'BuildprintMenuTest': 'buildprint-menu-results.json', 'ToolPouchClientTest': 'toolpouch-results.json',
                'BrbrIntegrationTest': 'brbr-integration-results.json', 'SideMouseEditorTest': 'side-mouse-editor-results.json',
                'ServerCameraChoiceTest': 'server-camera-results.json', 'ToolPouchToggleTest': 'toolpouch-toggle-results.json',
                'FolderWheelTest': 'folder-results.json', 'DowngradeTest': 'downgrade-results.json',
                'MoveSlotTest': 'move-slot-results.json', 'ModSettingsTest': 'mod-settings-results.json',
                'IconPickerTest': 'icon-results.json', 'ControlFolderTest': 'control-folder-results.json',
                'EditorLayoutTest': 'editor-layout-results.json', 'UpgradeTest': 'upgrade-results.json',
                'UpgradeSourceTest': 'upgrade-source-results.json', 'RestartTest': 'restart-results.json',
                'LayoutScaleTest': 'layout-scale-results.json', 'ContainerActionsTest': 'container-actions-results.json',
                'ElytraFlightTest': 'elytra-results.json', 'LookTest': 'look-results.json',
                'CarriedContainersClientTest': 'carried-containers-results.json'}
reports = [report_names[name] for name in test_names if name in report_names]
for name in reports:
    path = RUN / name
    if not path.exists():
        raise SystemExit(f'Missing test report: {name}')
    result = json.loads(path.read_text())
    print(name, 'passed:', result.get('passed'), 'checks:', len(result.get('checks', [])))
    if not result.get('passed'):
        print(path.read_text())
        raise SystemExit(f'Failed test report: {name}')
raise SystemExit(code)
