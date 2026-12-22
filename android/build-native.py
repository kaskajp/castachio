#!/usr/bin/env python3
"""Build the receiver from verified sources with 16 KB page support on macOS or Linux."""
import hashlib
import os
from pathlib import Path
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parent
SDK = Path(os.environ["ANDROID_HOME"]).resolve()
NDK = SDK / "ndk/28.2.13676358"
TOOLS = SDK / "cmake/3.22.1/bin"
LLVM = next((NDK / "toolchains/llvm/prebuilt").iterdir())
CACHE = ROOT / "distribution/build/sources"
BUILD = ROOT / "build/native"
TARGETS = {
    "arm64-v8a": ("arm64", "aarch64-linux-android"),
    "armeabi-v7a": ("arm", "arm-linux-androideabi"),
    "x86_64": ("x86_64", "x86_64-linux-android"),
}
ENV = dict(os.environ, ANDROID_NDK_ROOT=str(NDK), ANDROID_NDK_HOME=str(NDK),
           PATH=f"{LLVM}/bin:{TOOLS}:{os.environ['PATH']}", SOURCE_DATE_EPOCH="1797724800")

for flag in ("CPPFLAGS", "CFLAGS", "CXXFLAGS", "LDFLAGS", "CPATH", "LIBRARY_PATH"):
    ENV.pop(flag, None)


def run(directory, *args):
    subprocess.run(args, cwd=directory, env=ENV, check=True)


def sources():
    CACHE.mkdir(parents=True, exist_ok=True)
    for row in (ROOT / "distribution/native-sources.sha256").read_text().splitlines():
        digest, name, url = row.split()
        archive = CACHE / name
        if not archive.exists():
            run(CACHE, "curl", "--max-time", "180", "--proto", "=https", "-fsSL", url, "-o", name + ".part")
            (CACHE / (name + ".part")).replace(archive)
        if hashlib.sha256(archive.read_bytes()).hexdigest() != digest:
            raise ValueError(f"Unexpected digest for {archive}")
        if name.endswith(".zip"):
            with zipfile.ZipFile(archive) as source:
                source.extractall(BUILD)
                yield archive.stem, BUILD / source.namelist()[0].split("/")[0]
        else:
            yield "openssl", archive


def build_crypto(archive, directory, architecture):
    path = directory / archive.name.removesuffix(".tar.gz")
    directory.mkdir(parents=True, exist_ok=True)
    if not path.exists():
        run(directory, "tar", "xzf", archive)
    if not (path / "Makefile").exists():
        run(path, "./Configure", "android-" + architecture, "-D__ANDROID_API__=26",
            "-Wl,-z,max-page-size=16384", "-Wl,-z,common-page-size=16384",
            "shared", "no-tests", "no-engine", "no-module", "no-apps", "no-docs", "no-legacy")
    run(path, "make", "-j8", "build_libs")
    return path


def prepare_bridge(inputs):
    cpp = inputs["airplayer"] / "app/src/main/cpp"
    for dep in ["UxPlay", "alac", "libplist"]:
        link = cpp / "third_party" / dep
        if not link.is_symlink():
            if link.exists():
                link.rmdir()
            link.symlink_to(inputs[dep], target_is_directory=True)
    script = cpp / "CMakeLists.txt"
    original = script.read_text()
    start = original.index("# ---------- OpenSSL")
    end = original.index("# ---------- libplist")
    script.write_text(original[:start] + """
add_library(crypto SHARED IMPORTED)
set_target_properties(crypto PROPERTIES IMPORTED_LOCATION "${CRYPTO_DIR}/libcrypto.so"
    INTERFACE_INCLUDE_DIRECTORIES "${CRYPTO_DIR}/include")
""" + original[end:])
    callback = cpp / "android_raop_callbacks.c"
    callback.write_text(''.join(line for line in callback.read_text().splitlines(True)
                                if 'LOGI("on_video_play:' not in line))
    bridge = cpp / "native_bridge.cpp"
    code = bridge.read_text()
    start = code.index("        /* avoid UxPlay")
    end = code.index("        raop_set_plist", start)
    code = code[:start] + code[end:]
    init = code.index("    server_ctx_t *ctx =", code.index("NativeBridge_nativeInit("))
    bridge.write_text(code[:init] + """    int pin = requirePin ? random_pin() : 0;
    if (pin < 0) return 0;

""" + code[init:])
    return cpp


def build(abi, inputs, cpp):
    architecture, triple = TARGETS[abi]
    directory = BUILD / "android26" / abi
    crypto = build_crypto(inputs["openssl"], directory, architecture)
    run(directory, "cmake", "-S", cpp, "-B", "jni", "-G", "Ninja", "-DCMAKE_BUILD_TYPE=Release",
        f"-DCMAKE_TOOLCHAIN_FILE={NDK}/build/cmake/android.toolchain.cmake", "-DANDROID_PLATFORM=android-26",
        f"-DANDROID_ABI={abi}", "-DANDROID_STL=c++_shared", f"-DCRYPTO_DIR={crypto}")
    run(directory, "cmake", "--build", "jni", "--target", "airplay_native", "--parallel", "8")
    output = BUILD / "lib" / abi
    output.mkdir(parents=True, exist_ok=True)
    for binary in [directory / "jni/libairplay_native.so", crypto / "libcrypto.so",
                   LLVM / "sysroot/usr/lib" / triple / "libc++_shared.so"]:
        run(directory, "llvm-strip", "--strip-unneeded", "-o", output / binary.name, binary)


if __name__ == "__main__":
    BUILD.mkdir(parents=True, exist_ok=True)
    inputs = dict(sources())
    cpp = prepare_bridge(inputs)
    for abi in TARGETS:
        build(abi, inputs, cpp)
