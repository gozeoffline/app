#!/usr/bin/env python3
"""Installs the scanners used by scripts/verify-release.py into .tools/ (ignored by Git).

gitleaks and osv-scanner are official release files checked against the SHA-256 values below; semgrep comes from PyPI
at a fixed version, in its own virtual environment. To update one, change its version and its hashes together.
"""
import hashlib
import io
import os
import platform
import subprocess
import sys
import tarfile
import urllib.request
import venv
import zipfile
from pathlib import Path

TOOLS = Path(__file__).resolve().parent.parent / ".tools"
SEMGREP = "1.189.0"
GITLEAKS = "https://github.com/gitleaks/gitleaks/releases/download/v8.30.1/gitleaks_8.30.1_"
OSV = "https://github.com/google/osv-scanner/releases/download/v2.7.1/osv-scanner_"
FILES = {
    ("linux", "x64"): [
        (GITLEAKS + "linux_x64.tar.gz", "551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb"),
        (OSV + "linux_amd64", "fb7dab19a8bd9bbe5c3189f09d4b7ee1820c9553a23bac202648a56efd2f6ee8")],
    ("darwin", "arm64"): [
        (GITLEAKS + "darwin_arm64.tar.gz", "b40ab0ae55c505963e365f271a8d3846efbc170aa17f2607f13df610a9aeb6a5"),
        (OSV + "darwin_arm64", "b22c02877a811c8f78956e8643efa554932b7378f590d13f8e97d4e9448a29f3")],
    ("darwin", "x64"): [
        (GITLEAKS + "darwin_x64.tar.gz", "dfe101a4db2255fc85120ac7f3d25e4342c3c20cf749f2c20a18081af1952709"),
        (OSV + "darwin_amd64", "b8420d5485ba792626315f1bf9a5a2046e971d38eea75bf9090c38852dbc3b1b")],
    ("windows", "x64"): [
        (GITLEAKS + "windows_x64.zip", "d29144deff3a68aa93ced33dddf84b7fdc26070add4aa0f4513094c8332afc4e"),
        (OSV + "windows_amd64.exe", "7121dcf420aefbbf89a7f0050c4d3094e079ff93afd334dfc96f16b02ec85800")],
}


def download(url, sha256):
    # Only the fixed https addresses in FILES.
    # nosemgrep: python.lang.security.audit.dynamic-urllib-use-detected.dynamic-urllib-use-detected
    with urllib.request.urlopen(url, timeout=120) as r:
        data = r.read()
    actual = hashlib.sha256(data).hexdigest()
    if actual != sha256:
        sys.exit(f"SHA-256 mismatch, not installed: {url}\n  expected {sha256}\n  got      {actual}")
    return data


def member(archive, data, name):
    """Only the named file is taken out of the archive; nothing is extracted by path."""
    if archive.endswith(".zip"):
        return zipfile.ZipFile(io.BytesIO(data)).read(name)
    with tarfile.open(fileobj=io.BytesIO(data)) as t:
        return t.extractfile(name).read()


def main():
    system = platform.system().lower()
    arch = {"amd64": "x64", "x86_64": "x64", "aarch64": "arm64", "arm64": "arm64"}.get(platform.machine().lower())
    if (system, arch) not in FILES:
        sys.exit(f"No pinned build for {system}/{arch}; install gitleaks and osv-scanner yourself and put them on PATH.")
    exe = ".exe" if system == "windows" else ""
    TOOLS.mkdir(exist_ok=True)
    for (url, sha), name in zip(FILES[(system, arch)], ("gitleaks", "osv-scanner")):
        data = download(url, sha)
        if url.endswith((".zip", ".tar.gz")):
            data = member(url, data, name + exe)
        target = TOOLS / (name + exe)
        target.write_bytes(data)
        target.chmod(0o755)
        print("installed", target.name)
    env = TOOLS / "venv"
    venv.create(env, with_pip=True, clear=True)
    python = env / ("Scripts/python.exe" if os.name == "nt" else "bin/python")
    subprocess.run([str(python), "-m", "pip", "install", "--quiet", "--disable-pip-version-check",
                    f"semgrep=={SEMGREP}"], check=True)
    print("installed semgrep", SEMGREP)


if __name__ == "__main__":
    main()
