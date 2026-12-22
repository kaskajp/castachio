#!/usr/bin/env python3
"""Stage a private, deterministic Android source archive from this checkout."""
import hashlib
from pathlib import Path
import subprocess
import zipfile

HERE = Path(__file__).resolve().parent
ANDROID = HERE.parent
BUILD = HERE / 'build'
CACHE = BUILD / 'sources'
ARCHIVE = BUILD / 'castachio-android-source.zip'


def checksum(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def sources():
    CACHE.mkdir(parents=True, exist_ok=True)
    for lock in ['native-sources.sha256', 'maven-sources.sha256']:
        for row in (HERE / lock).read_text().splitlines():
            expected, name, url = row.split()
            source = CACHE / name
            if not source.exists():
                partial = source.with_suffix(source.suffix + '.part')
                subprocess.run(['curl', '-fsSL', '--proto', '=https', '--max-time', '180',
                                url, '-o', partial], check=True)
                if checksum(partial) != expected:
                    raise ValueError(f'Unexpected SHA-256 from {url}')
                partial.replace(source)
            if checksum(source) != expected:
                raise ValueError(f'Unexpected SHA-256 for {source}')
            yield source


def inputs():
    yield from sources()
    for path in ['README.md', 'gradlew', 'gradlew.bat', 'gradle.properties', 'settings.gradle',
                 'gradle/wrapper/gradle-wrapper.jar', 'gradle/wrapper/gradle-wrapper.properties',
                 'app/build.gradle', 'app/airplayer.gradle', 'build-native.py', 'distribution/README.md',
                 'distribution/dependencies.gradle', 'distribution/source-kit.py',
                 'distribution/verify-package.py', 'distribution/dependencies.sha256',
                 'distribution/native-sources.sha256', 'distribution/maven-sources.sha256']:
        yield ANDROID / path
    for path in [ANDROID / 'LICENSE', ANDROID / 'NOTICE']:
        if path.exists():
            yield path
    for folder in [ANDROID / 'app/src', HERE / 'assets']:
        for path in folder.rglob('*'):
            if path.is_dir() or path.name == '.DS_Store':
                continue
            if path.suffix not in {'.java', '.kt', '.xml', '.png', '.webp', '.ttf', '.txt'}:
                raise ValueError(f'Check whether this new file belongs in the source kit: {path}')
            yield path


def add(archive, name, data, executable=False):
    entry = zipfile.ZipInfo(name)
    entry.create_system = 3
    entry.external_attr = (0o100755 if executable else 0o100644) << 16
    archive.writestr(entry, data)


def stage():
    subprocess.run(['./gradlew', '-I', 'distribution/dependencies.gradle',
                    ':app:distributionDependencies'], cwd=ANDROID, check=True)
    if (BUILD / 'dependencies.txt').read_bytes() != (HERE / 'dependencies.sha256').read_bytes():
        raise ValueError('Release dependencies changed. Review sources and notices before packaging.')
    files = sorted(inputs())
    partial = ARCHIVE.with_suffix('.part')
    with zipfile.ZipFile(partial, 'w') as archive:
        manifest = []
        for path in files:
            if path.is_symlink():
                raise ValueError(f'Refusing symlink {path}')
            name = path.relative_to(ANDROID).as_posix()
            data = path.read_bytes()
            manifest.append(f'{hashlib.sha256(data).hexdigest()}  {name}\n')
            add(archive, name, data, name == 'gradlew')
        add(archive, 'SHA256SUMS', ''.join(manifest).encode())
    with zipfile.ZipFile(partial) as archive:
        for line in archive.read('SHA256SUMS').decode().splitlines():
            digest, name = line.split('  ', 1)
            if hashlib.sha256(archive.read(name)).hexdigest() != digest:
                raise ValueError(f'Source archive checksum mismatch for {name}')
    partial.replace(ARCHIVE)
    print(f'{checksum(ARCHIVE)}  {ARCHIVE}')


if __name__ == '__main__':
    stage()
