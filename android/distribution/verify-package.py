#!/usr/bin/env python3
"""Check Castachio notices, native artifacts and 16 KB alignment in an APK or AAB."""
from pathlib import Path
import struct
import sys
import zipfile

ANDROID = Path(__file__).resolve().parents[1]
PAGE_SIZE = 16384
ABIS = {'arm64-v8a', 'armeabi-v7a', 'x86_64'}
LIBRARIES = {'libairplay_native.so', 'libc++_shared.so', 'libcrypto.so'}


def check_elf(data):
    if data[:6] != b'\x7fELF\x02\x01':
        raise ValueError('expected a little-endian 64-bit ELF')
    offset, = struct.unpack_from('<Q', data, 32)
    stride, count = struct.unpack_from('<HH', data, 54)
    loads = []
    for index in range(count):
        kind, _, pos, address, _, _, _, alignment = struct.unpack_from(
            '<IIQQQQQQ', data, offset + index * stride)
        if kind == 1:  # PT_LOAD
            loads.append(alignment)
            if alignment < PAGE_SIZE or (pos - address) % PAGE_SIZE:
                raise ValueError(f'PT_LOAD alignment {alignment}, file offset {pos}, vaddr {address}')
    if not loads:
        raise ValueError('missing PT_LOAD')


def check_package(path):
    prefix = 'base/' if path.suffix == '.aab' else ''
    with zipfile.ZipFile(path) as archive, path.open('rb') as binary:
        for root in [ANDROID / 'distribution/assets', ANDROID / 'app/src/main/assets']:
            for notice in root.rglob('*.txt'):
                entry = prefix + 'assets/' + notice.relative_to(root).as_posix()
                if archive.read(entry) != notice.read_bytes():
                    raise ValueError(f'Stale notice {entry}')
        with zipfile.ZipFile(ANDROID / 'distribution/build/sources/airplayer.zip') as source:
            license_name, = [name for name in source.namelist() if name.endswith('/LICENSE')]
            if archive.read(prefix + 'assets/AirPlayer-GPL-3.0.txt') != source.read(license_name):
                raise ValueError('AirPlayer license mismatch')
        expected = {f'{prefix}lib/{abi}/{name}' for abi in ABIS for name in LIBRARIES}
        actual = {name for name in archive.namelist() if name.endswith('.so')}
        if actual != expected:
            raise ValueError(f'Unexpected or missing libraries {actual ^ expected}')
        for name in sorted(actual):
            abi, library = name.split('/')[-2:]
            data = archive.read(name)
            if data != (ANDROID / 'build/native/lib' / abi / library).read_bytes():
                raise ValueError(f'Native build mismatch for {name}')
            if abi != 'armeabi-v7a':
                try:
                    check_elf(data)
                except ValueError as error:
                    raise ValueError(f'{name} {error}') from error
            info = archive.getinfo(name)
            if not prefix and info.compress_type == zipfile.ZIP_STORED:
                binary.seek(info.header_offset + 26)
                filename_size, extra_size = struct.unpack('<HH', binary.read(4))
                if (binary.tell() + filename_size + extra_size) % PAGE_SIZE:
                    raise ValueError(f'APK library offset is unaligned for {name}')
    print(f'{path.name} passed notice, native artifact and 64-bit ELF checks' +
          ('. Check generated APK offsets separately.' if prefix else ' and APK offset checks.'))


if __name__ == '__main__':
    if len(sys.argv) < 2:
        sys.exit('Usage: python3 distribution/verify-package.py ARTIFACT.apk [ARTIFACT.aab ...]')
    for argument in sys.argv[1:]:
        check_package(Path(argument))
