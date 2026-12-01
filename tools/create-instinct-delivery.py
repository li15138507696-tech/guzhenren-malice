"""Package the locally verified 1.9.0 integration without worlds or dependencies."""
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parent.parent
BUILD = ROOT / 'build'
OUT = BUILD / 'delivery' / 'GuJie100Days-1.9.0-BeastInstinct-20261126'
OUT.mkdir(parents=True, exist_ok=True)
EVIDENCE = OUT / 'evidence'
EVIDENCE.mkdir(exist_ok=True)


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest().upper()


def last_launch(path):
    data = path.read_text(encoding='utf-8', errors='replace')
    lines = data.splitlines(keepends=True)
    starts = [i for i, line in enumerate(lines) if 'ModLauncher running:' in line]
    return ''.join(lines[starts[-1]:]) if starts else data


artifacts = []
for variant, suffix in [('98', '9.8'), ('104', '10.4'), ('1122', '11.22')]:
    jar = BUILD / 'libs' / f'蛊界100天-1.9.0-{suffix}.jar'
    runtime = BUILD / f'runtime-instinct-{variant}-integration' / 'mods' / jar.name
    assert sha(jar) == sha(runtime), f'Untested artifact: {jar}'
    destination = OUT / jar.name
    destination.write_bytes(jar.read_bytes())
    artifacts.append({'variant': suffix, 'file': jar.name, 'sha256': sha(jar)})
    source = BUILD / 'instinct-integration' / f'instinct-{variant}-final.log'
    data = last_launch(source)
    assert 'HUNDRED_INSTINCT SUMMARY PASS' in data and 'HUNDRED_INSTINCT SUMMARY FAIL' not in data
    (EVIDENCE / source.name).write_text(data, encoding='utf-8')
    for kind in ['build', 'verify', 'testmod']:
        path = BUILD / 'instinct-integration' / f'{kind}-{variant}.log'
        if path.exists():
            (EVIDENCE / path.name).write_bytes(path.read_bytes())

for path in (BUILD / 'instinct-integration-lifecycle').glob('*-final.log'):
    assert 'SUMMARY PASS' in path.read_text(encoding='utf-8', errors='replace')
    (EVIDENCE / path.name).write_bytes(path.read_bytes())

restart = last_launch(BUILD / 'instinct-integration' / 'restart-1122-final.log')
assert 'SUMMARY PASS' in restart
(EVIDENCE / 'restart-1122-final.log').write_text(restart, encoding='utf-8')
client_dir = BUILD / 'runtime-instinct-1122-client-integration'
assert sha(client_dir / 'mods' / artifacts[2]['file']) == artifacts[2]['sha256']
client = last_launch(client_dir / 'client-console.log')
assert 'HUNDRED_CLIENT PASS real six-rank model present=true bars=2' in client
assert 'HUNDRED_CLIENT boss view completed connected ticks=311; alive=true' in client
assert 'HUNDRED_CLIENT FAIL' not in client
(EVIDENCE / 'client-1122-final.log').write_text(client, encoding='utf-8')
(EVIDENCE / 'client-server-1122-final.log').write_text(
    last_launch(BUILD / 'runtime-instinct-1122-integration' / 'console.log'), encoding='utf-8')
for path in (client_dir / 'screenshots').glob('*.png'):
    (EVIDENCE / path.name).write_bytes(path.read_bytes())

source_zip = OUT / 'GuJie100Days-1.9.0-source.zip'
with ZipFile(source_zip, 'w', ZIP_DEFLATED) as archive:
    for folder in ['src', 'tools', 'tests', 'docs']:
        for path in sorted((ROOT / folder).rglob('*')):
            if path.is_file() and not any(p in ['__pycache__', 'node_modules'] for p in path.parts):
                archive.write(path, path.relative_to(ROOT).as_posix())
    for name in ['README.md', 'version.properties', '.gitignore']:
        archive.write(ROOT / name, name)
with ZipFile(source_zip) as archive:
    assert archive.testzip() is None
    assert 'src/main/java/net/guzhenren/malice/hundred/HundredInstinctGoal.java' in archive.namelist()
    assert all(not n.startswith(('build/', '.git/', 'run/', 'saves/')) for n in archive.namelist())

doc = ROOT / 'docs' / '1.9.0-野兽本能接入.md'
(OUT / doc.name).write_bytes(doc.read_bytes())
manifest = {
    'version': '1.9.0', 'date': '2026-11-26', 'minecraft': '1.21.1', 'neoforge_runtime': '21.1.259',
    'source_input_sha256': '5FBE2B5AA8FC58244943E3EEC75FD3B815931060955AD8F93522C3F355707D90',
    'baseline': '1d4d4bc', 'artifacts': artifacts, 'source_sha256': sha(source_zip),
    'verification': {
        'static_and_compile': 'PASS, all three variants; ten pure rule suites',
        'isolated_instinct_servers': 'PASS, all three variants, forced native HuiLang and Y192 arena',
        '1122_regression': {'boss': 68, 'permissions': 19, 'realms': 71, 'damage_drops': 32,
                            'direct_drops': 32, 'loot_sources': 22, 'rewards': 71, 'phases': 78,
                            'spawn_diagnostics': 7, 'main': 56},
        '1122_restart': 'PASS, five assertions',
        '1122_client': 'PASS, actual connection, native boss model, two bars, scripted skills/respawn',
        'human_combat_and_long_duration': 'NOT ACCEPTED: no human multiplayer/balance/100-day soak or all-mod-combinations proof',
    },
    'notes': ['Install one matching adapter only. Do not install test mods.',
              'Existing source and old artifacts preserved; no user save migration or production installation.',
              'Native resource/animation warnings remain; runtime success does not mean zero-error logs.'],
}
(OUT / 'verification.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding='utf-8')
package = OUT.parent / (OUT.name + '.zip')
with ZipFile(package, 'w', ZIP_DEFLATED) as archive:
    for path in sorted(OUT.rglob('*')):
        if path.is_file():
            archive.write(path, path.relative_to(OUT).as_posix())
with ZipFile(package) as archive:
    assert archive.testzip() is None
    for artifact in artifacts:
        assert hashlib.sha256(archive.read(artifact['file'])).hexdigest().upper() == artifact['sha256']
print(json.dumps({'package': str(package), 'sha256': sha(package), 'artifacts': artifacts}, ensure_ascii=False, indent=2))
