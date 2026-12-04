#!/usr/bin/env python3
"""Package the exact TSRK release source and its pinned llama.cpp source."""
import hashlib
import io
import pathlib
import subprocess
import sys
import tarfile
import zipfile

COMMIT = '2964df14f78f3be3c3c9eae6e90ca340ee019594'
LLAMA = '6f5c9ad21746f69bbb7f3cb295a90e53fe316963'
EXPECTED_SHA256 = 'ad5fffc3c27c0c0f918a47bdc006bc2cef022fb56275d94d71913765ab143052'
if len(sys.argv) != 3:
    raise SystemExit('Usage: package_tsrk_source.py LLAMA_TAR OUTPUT_ZIP')
tar_path, output = map(pathlib.Path, sys.argv[1:])
assert hashlib.sha256(tar_path.read_bytes()).hexdigest() == EXPECTED_SHA256, 'llama.cpp tar checksum mismatch'
project = subprocess.check_output(['git', 'archive', '--format=tar', COMMIT, 'peta', '.github/workflows/peta-apk.yml'])
readme = f'''TSRK 2.0.1 SOURCE BUNDLE

TSRK source project: peta/ (the application name is TSRK; its historical folder and Android package retain the name peta).
Exact source commit used for the published APK: {COMMIT}
Android build workflow: .github/workflows/peta-apk.yml
Native engine source used by this build: third_party/llama.cpp/
Exact llama.cpp commit: {LLAMA}
Native source tarball SHA-256: {EXPECTED_SHA256}

This contains the full tracked application project and the full pinned llama.cpp source archive, including their licenses. It does not contain the compiled APK, model weights, Android SDK/NDK, Gradle, or AndroidX/Kotlin/other Maven dependency sources and binaries. A build still requires those tools and dependencies. The original CMake configuration downloads llama.cpp; to use the included copy instead, pass CMake's FETCHCONTENT_SOURCE_DIR_LLAMA_CPP option pointing at third_party/llama.cpp (absolute path). The app source is unchanged from the release commit.
'''
count = [0, 0]
with zipfile.ZipFile(output, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=6, allowZip64=True) as z:
    z.writestr('README-SOURCE.txt', readme)
    def add_members(t, prefix, strip, bucket):
        for member in t:
            if not member.isfile():
                if not member.isdir():
                    raise ValueError(f'Unexpected non-file archive member: {member.name}')
                continue
            parts = pathlib.PurePosixPath(member.name).parts
            if not parts or parts[0] == '/' or '..' in parts or len(parts) <= strip:
                raise ValueError(f'Unsafe archive member: {member.name}')
            name = prefix + '/'.join(parts[strip:])
            stream = t.extractfile(member)
            if stream is None:
                raise ValueError(f'Cannot read archive member: {member.name}')
            with stream, z.open(name, 'w', force_zip64=True) as dest:
                while chunk := stream.read(1024 * 1024):
                    dest.write(chunk)
            count[bucket] += 1
    with tarfile.open(fileobj=io.BytesIO(project), mode='r:') as source:
        add_members(source, '', 0, 0)
    with tarfile.open(tar_path, 'r:gz') as source:
        add_members(source, 'third_party/llama.cpp/', 1, 1)

with zipfile.ZipFile(output) as z:
    if z.testzip() is not None:
        raise ValueError('ZIP integrity check failed')
    names = z.namelist()
    assert 'versionName = "2.0.1"' in z.read('peta/app/build.gradle.kts').decode()
    assert '<string name="app_name">TSRK</string>' in z.read('peta/app/src/main/res/values/strings.xml').decode()
    for name in ['peta/app/src/main/java/com/peta/workspace/ui/HotelScreen.kt',
                 'peta/app/src/main/java/com/peta/workspace/web/WebAiBridge.kt',
                 'peta/app/src/main/cpp/local_llama.cpp', 'third_party/llama.cpp/CMakeLists.txt',
                 'third_party/llama.cpp/LICENSE']:
        assert name in names and z.getinfo(name).file_size > 0, name
    assert count[0] == 89 and count[1] == 4605, count
    assert not any(n.startswith(('BedrockTools', 'water_mod', 'fix_water_mod', 'v3_cine_mod')) for n in names)
print(f'Verified {count[0]} project files and {count[1]} llama.cpp files; {output.stat().st_size} bytes')
print('SHA-256:', hashlib.sha256(output.read_bytes()).hexdigest())
