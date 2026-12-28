#!/usr/bin/env python3
"""Goze release gate: checks everything PUBLISHING_RULES.md and INTERNATIONALIZATION_RULES.md ask for that a machine
can check.

    python scripts/verify-release.py             full gate (needed before every release)
    python scripts/verify-release.py --staged    pre-commit hook: what is staged
    python scripts/verify-release.py --message F commit-msg hook: the message in file F
    python scripts/verify-release.py --push      pre-push hook: the commits being pushed (refs on stdin), then tests

Every check ends as PASS, FAIL, NOT VERIFIED (could not run) or NOT APPLICABLE. Exit code: 0 all passed, 1 something
failed, 2 a required check could not run. A check that could not run never counts as passed, and there is no option to
skip one. Secrets are never printed: only the rule, the file and the line.

Scanners (python scripts/install-tools.py puts them in .tools/): gitleaks, osv-scanner, semgrep.
Private patterns: a file outside the repository with one regular expression per line (names, device serials, internal
project names) can be set with  git config goze.privatePatterns /path/to/file  ; matches are reported by line number.
"""
import argparse
import fnmatch
import hashlib
import importlib.util
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import urllib.request
import xml.etree.ElementTree as ET  # Gradle's own test results only. nosemgrep: python.lang.security.use-defused-xml.use-defused-xml
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "build" / "release"
TOOLS_DIR = ROOT / ".tools"
PASS, FAIL, NOT_VERIFIED, NA = "PASS", "FAIL", "NOT VERIFIED", "NOT APPLICABLE"
SHOWN = 12  # findings listed per check

_spec = importlib.util.spec_from_file_location("verify_i18n", Path(__file__).resolve().parent / "verify-i18n.py")
i18n = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(i18n)

# ---------------------------------------------------------------- rules

# Never published, whatever the content. .gitignore keeps them out by default; this catches `git add -f`.
FORBIDDEN_PATHS = [
    (r"(^|/)\.env(\.(?!example$)[^/]*)?$", "environment file"),
    (r"\.(jks|keystore|p12|pfx|pem|key|p8)$|(^|/)id_(rsa|dsa|ecdsa|ed25519)$", "key or keystore"),
    (r"(^|/)(keystore|signing|local)\.properties$|(^|/)(google-services|credentials[^/]*|service-account[^/]*)\.json$",
     "private configuration"),
    (r"(^|/)\.(claude|cursor|codex|gemini|continue|windsurf|aider[^/]*|idea|vscode)(/|$)|(^|/)\.(cursorrules|mcp\.json)$",
     "development tool configuration"),
    (r"(?i)(^|/)(claude|agents|gemini|handoff)([._-][^/]*)?\.md$|(^|/)copilot-instructions\.md$",
     "development assistant instructions"),
    (r"(?i)(^|/)(prompts?|sessions?|transcripts?|conversations?|chat[_-]?logs?)([._-][^/]*)?\.(md|txt|jsonl?|html)$",
     "development conversation or prompt"),
    (r"\.(log|hprof|dmp|trace|part|tmp|bak|orig|rej|swp|db|sqlite3?|iml|map)$|~$|(^|/)(\.DS_Store|Thumbs\.db)$",
     "log, dump, database or temporary file"),
    (r"(^|/)(build|\.gradle|\.cxx|__pycache__|\.tools|node_modules)/", "build output or cache"),
    (r"\.(apk|aab|gguf|safetensors|so|dex|zip|7z|rar|tar|gz|docx?|xlsx?|pptx?)$", "package, model, archive or office file"),
]

# Signatures that development tools add on their own. People's Co-authored-by lines stay.
TOOLS = r"(?:claude|anthropic|chatgpt|openai|codex|copilot|cursor|gemini|aider|devin|windsurf|codeium|amazon q|jules)"
ATTRIBUTION = [
    (re.compile(r"(?im)^\W*co-authored-by:.*\b" + TOOLS + r"\b"), "automatic co-author line of a development tool"),
    (re.compile(r"(?im)^\W*co-authored-by:.*<[^>]*(?:no-?reply|agent|bot)@(?!users\.noreply\.github\.com)"),
     "co-author line with an automatic address"),
    (re.compile(r"(?im)^\W*(?:generated|created|written|authored|built|made|powered|assisted)[ -](?:with|by)\b[^\n]{0,20}\b"
                + TOOLS + r"\b"), "development tool signature"),
    (re.compile(r"(?i)https?://(?:www\.)?(?:claude\.ai/(?:code|chat|share)|chatgpt\.com/(?:c|share|codex)|chat\.openai\.com|"
                r"cursor\.com/(?:agents|share)|g\.co/gemini/share)\b"), "link to a development session"),
    (re.compile(r"(?im)^\W*(?:[a-z]+-)?session(?:-id|-url)?:\s*\S+"), "development session identifier"),
]
# These files have to spell the patterns out.
ATTRIBUTION_EXEMPT = {"scripts/verify-release.py", "scripts/tests/test_verify_release.py"}

# Binary files are opaque to reviewers: each one is listed here with its SHA-256 after its origin has been checked.
BINARIES = {
    "gradle/wrapper/gradle-wrapper.jar": "498495120a03b9a6ab5d155f5de3c8f0d986a449153702fb80fc80e134484f17",
    "theme/assets/fonts/inter_400.ttf": "40d692fce188e4471e2b3cba937be967878f631ad3ebbbdcd587687c7ebe0c82",
    "theme/assets/fonts/inter_600.ttf": "78a843fade9d4612a5567302fb595b56976eb5fcebf4fea5a5912d638bafcde3",
    "theme/assets/fonts/inter_700.ttf": "288316099b1e0a47a4716d159098005eef7c0066921f34e3200393dbdb01947f",
    "fastlane/metadata/android/en-US/images/icon.png": "189acd785d5d00acdacad0cd1168c4d7a37608d1beb1e9e8a9b2f7a60cb92d23",
    # Store screenshots: the release build on an Android 16 emulator, no personal data.
    "fastlane/metadata/android/en-US/images/phoneScreenshots/1_home.png":
        "b9bba6e58339762d68d89e33ce3accc0f0c3cbe9d4250c4406340319b19387d8",
    "fastlane/metadata/android/en-US/images/phoneScreenshots/2_face_to_face.png":
        "38ab21abc40214c3e2a28022ae55787fc018d4a5d2532537e71434d084fc9e99",
    "fastlane/metadata/android/en-US/images/phoneScreenshots/3_phrases.png":
        "155c34f52a109a2076e73ccfa6283203aefe80e40180dd6d8b930e747e34252d",
    "fastlane/metadata/android/en-US/images/phoneScreenshots/4_translate.png":
        "51e625206ba27ae634c09e2a0d3269f88f065e55b0e383877db40f1734fbd405",
    "fastlane/metadata/android/en-US/images/phoneScreenshots/5_ask.png":
        "95f3c8d0b4ed8128b80540d702e20e8c82dd8fee86ab9f5d59994e9f7ff38bb5",
    "fastlane/metadata/android/en-US/images/phoneScreenshots/6_models.png":
        "58bb40b0abb7238ab4c021b39643cc40d6421cbdfe808a43800f9de537873701",
    "fastlane/metadata/android/tr-TR/images/phoneScreenshots/1_home.png":
        "12b043f48d22f0b1f00847e5c9bb606a1f90ac6c482152a5a7258ab792354866",
    "fastlane/metadata/android/tr-TR/images/phoneScreenshots/2_face_to_face.png":
        "4da3f5332644ce732327119b77d71058ee712eaafb23843d833c251e7e2a99ef",
    "fastlane/metadata/android/tr-TR/images/phoneScreenshots/3_phrases.png":
        "7575a3ddbd8e1cb2ca6929da8ed0229dcbcd7f0c40f32bd54117dec7f8c63e9c",
    "fastlane/metadata/android/tr-TR/images/phoneScreenshots/4_translate.png":
        "a1febe0754e0a19fce4d8564379c3c5d64b6dcc0de0ceae72148145ee54d1134",
    "fastlane/metadata/android/tr-TR/images/phoneScreenshots/5_ask.png":
        "a0a45a77d021d5c962be1f351cb7d0ae398b63de30d51164cd41402ad3fb0573",
    "fastlane/metadata/android/tr-TR/images/phoneScreenshots/6_models.png":
        "514f19519f5e471d3f7375defb4753951a8924a1a2bd0fe199a018d3841b00e7",
}
PNG_ALLOWED = {"IHDR", "PLTE", "tRNS", "IDAT", "IEND", "sRGB", "gAMA", "cHRM", "sBIT", "bKGD", "pHYs"}

# What the APK contains besides Goze's own code: name, SPDX license, purl, license text in the repository.
# {commit} is the pinned llama.cpp commit.
COMPONENTS = [
    ("llama.cpp", "MIT", "pkg:github/ggml-org/llama.cpp@{commit}", "licenses/llama.cpp-MIT.txt"),
    ("llamafile", "MIT", None, "licenses/llamafile-MIT.txt"),
    ("YaRN", "MIT", None, "licenses/yarn-MIT.txt"),
    ("Inter", "OFL-1.1", "pkg:github/rsms/inter", "theme/assets/fonts/INTER_LICENSE.txt"),
    ("Material Icons", "Apache-2.0", "pkg:github/google/material-design-icons", "LICENSE"),
]

SEMGREP_CONFIGS = ["p/java", "p/security-audit", "p/secrets", "p/c", "p/python", "p/mobsfscan", "p/github-actions"]
# Rules left out of the gate, with the reason. Single findings are excused where they are, with a nosemgrep comment.
SEMGREP_EXCLUDED = {
    # Flags every setVisibility(GONE). The views it finds are buttons and status texts; none holds private data.
    "android_hidden_ui",
}


# ---------------------------------------------------------------- helpers

class Report:
    def __init__(self):
        self.rows = []

    def add(self, name, status, details=()):
        details = [details] if isinstance(details, str) else list(details)
        self.rows.append((name, status, details))
        print(f"[{status}] {name}", flush=True)
        for d in details[:SHOWN]:
            print("    " + d, flush=True)
        if len(details) > SHOWN:
            print(f"    … and {len(details) - SHOWN} more", flush=True)

    def outcome(self, name, found, error=None, passed=()):
        """Findings fail the check; an error without findings means it was not verified."""
        if found:
            self.add(name, FAIL, list(found) + ([error] if error else []))
        elif error:
            self.add(name, NOT_VERIFIED, error)
        else:
            self.add(name, PASS, passed)

    def exit_code(self):
        states = [s for _, s, _ in self.rows]
        return 1 if FAIL in states else 2 if NOT_VERIFIED in states or not states else 0


def run(args, binary=False, **kw):
    if not binary:
        kw.update(encoding="utf-8", errors="replace")
    return subprocess.run([str(a) for a in args], cwd=kw.pop("cwd", ROOT), capture_output=True, **kw)


def git(*args, check=True):
    r = run(["git", "-c", "core.quotepath=off", *args])
    if check and r.returncode:
        raise RuntimeError(f"git {args[0]}: {r.stderr.strip()}")
    return r.stdout


def tool(name):
    exe = name + (".exe" if os.name == "nt" else "")
    for p in (TOOLS_DIR / exe, TOOLS_DIR / "venv/Scripts" / exe, TOOLS_DIR / "venv/bin" / exe):
        if p.is_file():
            return str(p)
    return shutil.which(name)


def missing(name):
    return f"{name} not found: python scripts/install-tools.py"


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def read(path):
    return (ROOT / path).read_text(encoding="utf-8")


def publishable():
    """Tracked files plus new ones that are not ignored: everything the next `git add` could publish."""
    names = git("ls-files", "-z", "-co", "--exclude-standard").split("\0")
    return sorted({n for n in names if n and (ROOT / n).is_file()})


def private_patterns():
    """[(line number, pattern)], or None when not configured. A configured but unreadable file is an error."""
    path = git("config", "--get", "goze.privatePatterns", check=False).strip()
    if not path:
        return None
    lines = Path(path).read_text(encoding="utf-8").splitlines()
    return [(i, re.compile(s.strip(), re.I)) for i, s in enumerate(lines, 1) if s.strip() and not s.startswith("#")]


# ---------------------------------------------------------------- checks on names and content

def forbidden(path):
    for pattern, reason in FORBIDDEN_PATHS:
        if re.search(pattern, path):
            return reason
    return None


def attribution(text):
    return [reason for pattern, reason in ATTRIBUTION if pattern.search(text)]


def private_hits(text, patterns):
    return [f"private pattern {i}" for i, p in patterns or () if p.search(text)]


def text_findings(name, data, patterns, note=""):
    """data: bytes of one file. Binary files are judged by binary_findings instead."""
    if b"\0" in data[:8000]:
        return []
    text = data.decode("utf-8", "replace")
    found = [] if name in ATTRIBUTION_EXEMPT else attribution(text)
    return [f"{name}{note}: {r}" for r in found + private_hits(text, patterns)]


def message_findings(where, message, patterns):
    found = attribution(message) + private_hits(message, patterns)
    if re.search(r"(?i)\b[a-z]:[\\/]+users[\\/]|/home/\w|/users/\w", message):
        found.append("local path")
    return [f"{where}: {r}" for r in found]


def png_chunks(data):
    chunks, i = [], 8
    while i + 8 <= len(data):
        size, kind = struct.unpack(">I4s", data[i:i + 8])
        chunks.append(kind.decode("latin-1"))
        i += 12 + size
    return chunks


def metadata_findings(name, data):
    if data[:8] == b"\x89PNG\r\n\x1a\n":
        extra = sorted(set(png_chunks(data)) - PNG_ALLOWED)
        return [f"{name}: PNG metadata {', '.join(extra)}"] if extra else []
    if data[:3] == b"\xff\xd8\xff" and (b"Exif\0" in data[:65536] or b"http://ns.adobe.com/xap" in data[:65536]):
        return [f"{name}: JPEG EXIF/XMP metadata"]
    if data[:4] == b"RIFF" and data[8:12] == b"WEBP" and (b"EXIF" in data or b"XMP " in data):
        return [f"{name}: WebP metadata"]
    if data[:5] == b"%PDF-":
        return [f"{name}: PDF (author and edit metadata cannot be judged automatically)"]
    return []


def binary_findings(name, data):
    if b"\0" not in data[:8000]:
        return []
    known = BINARIES.get(name)
    if known is None:
        return [f"{name}: binary file not listed in BINARIES (check its origin, then add its SHA-256)"]
    return [] if hashlib.sha256(data).hexdigest() == known else [f"{name}: content differs from the SHA-256 in BINARIES"]


# ---------------------------------------------------------------- scanners

def gitleaks(args):
    """(findings, error). gitleaks redacts the values itself; they are never read here."""
    exe = tool("gitleaks")
    if not exe:
        return [], missing("gitleaks")
    with tempfile.TemporaryDirectory() as d:
        report = Path(d) / "r.json"
        r = run([exe, *args, "--config", ROOT / ".gitleaks.toml", "--redact=100", "--no-banner", "--log-level=error",
                 "--exit-code=3", "--report-format=json", "--report-path", report])
        if r.returncode not in (0, 3) or not report.is_file():
            return [], f"gitleaks failed (exit {r.returncode})"
        items = json.loads(report.read_text(encoding="utf-8") or "[]") or []
    found = sorted({f"{i['File']}:{i['StartLine']}: {i['RuleID']}" + (f" ({i['Commit'][:7]})" if i.get("Commit") else "")
                    for i in items})
    return found, "gitleaks reported findings without details" if r.returncode == 3 and not found else None


def scan_contents(files):
    """gitleaks over {name: bytes}. The working folder itself also holds ignored build output."""
    with tempfile.TemporaryDirectory() as d:
        root = Path(d).resolve()
        for n, data in files.items():
            p = root / n
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_bytes(data)
        found, error = gitleaks(["dir", root])
        return [f.replace("\\", "/").replace(root.as_posix() + "/", "") for f in found], error


def blobs(revs):
    """(path, content) of every file version reachable from revs."""
    listing = [line.split(" ", 1) for line in git("rev-list", "--objects", *revs).splitlines() if " " in line]
    p = subprocess.Popen(["git", "cat-file", "--batch"], cwd=ROOT, stdin=subprocess.PIPE, stdout=subprocess.PIPE)
    for sha, name in listing:
        p.stdin.write((sha + "\n").encode())
        p.stdin.flush()
        _, kind, size = p.stdout.readline().split()
        data = p.stdout.read(int(size))
        p.stdout.read(1)
        if kind == b"blob":
            yield name, data
    p.stdin.close()
    p.wait()


def history_findings(revs, patterns):
    """Messages, names and contents of all commits in revs: (messages, files, number of commits)."""
    messages, files = [], []
    log = [c.strip("\n") for c in git("log", "--format=%H%x1f%B%x1e", *revs).split("\x1e") if c.strip()]
    for c in log:
        sha, message = c.split("\x1f", 1)
        messages += message_findings(f"commit {sha[:7]}", message, patterns)
    for name in set(git("log", "-m", "--name-only", "--format=", *revs).splitlines()):
        if name and forbidden(name):
            files.append(f"{name} (history): {forbidden(name)}")
    for name, data in blobs(revs):
        files += text_findings(name, data, patterns, " (history)")
    return sorted(set(messages)), sorted(set(files)), len(log)


# ---------------------------------------------------------------- full gate

def check_files(report, patterns):
    names = publishable()
    data = {n: (ROOT / n).read_bytes() for n in names}
    new = [n for n in git("ls-files", "-z", "-o", "--exclude-standard").split("\0") if n]
    report.add("1 Files to publish", PASS, f"{len(names)} files" + (f", {len(new)} not yet added" if new else ""))
    report.outcome("2 Secrets and personal data", *scan_contents(data))
    found = [f"{n}: {forbidden(n)}" for n in names if forbidden(n)]
    for n in names:
        found += text_findings(n, data[n], patterns)
    report.outcome("3 Private files and tool traces", found, None,
                   "private patterns: " + ("not configured" if patterns is None else f"{len(patterns)} active"))
    return data


def check_history(report, patterns):
    if git("rev-parse", "--is-shallow-repository").strip() == "true":
        for n in ("4 Commit messages", "5 Git history"):
            report.add(n, NOT_VERIFIED, "shallow clone: git fetch --unshallow")
        return
    revs = ["HEAD", "--branches", "--tags", "--remotes"]
    messages, files, count = history_findings(revs, patterns)
    report.outcome("4 Commit messages", messages, None, f"{count} commits")
    leaks, error = gitleaks(["git", ".", "--log-opts=" + " ".join(revs)])
    report.outcome("5 Git history", files + leaks, error, f"{count} commits: file names, contents, secrets")


def check_metadata(report, data):
    found = []
    for n, d in data.items():
        found += metadata_findings(n, d) + binary_findings(n, d)
    report.outcome("6 Metadata and binary files", found, None, f"{len(BINARIES)} known binary files")


def llama_pin():
    cmake = read("goze/src/main/cpp/CMakeLists.txt")
    commit = re.search(r"set\(LLAMA_COMMIT ([0-9a-f]{40})\)", cmake)
    digest = re.search(r"set\(LLAMA_SHA256 ([0-9a-f]{64})\)", cmake)
    return commit and commit.group(1), digest and digest.group(1)


def action_findings(name, text):
    found = []
    for i, line in enumerate(text.splitlines(), 1):
        m = re.match(r"\s*(?:-\s*)?uses:\s*(\S+)", line)
        if m and not m.group(1).startswith("./") and not re.search(r"@[0-9a-f]{40}$", m.group(1)):
            found.append(f"{name}:{i}: action not pinned to a commit SHA")
    return found


def submodule_findings(commit, index):
    """index: `git ls-files -s third_party/llama.cpp`; the submodule has to be LLAMA_COMMIT."""
    m = re.match(r"160000 ([0-9a-f]{40}) ", index)
    if not m:
        return ["third_party/llama.cpp: the llama.cpp submodule is missing"]
    if m.group(1) != commit:
        return [f"third_party/llama.cpp: submodule is {m.group(1)[:12]}, CMakeLists.txt pins {(commit or '?')[:12]}"]
    return []


def pin_findings():
    found = []
    if None in llama_pin():
        found.append("CMakeLists.txt: llama.cpp has to be pinned by commit and SHA-256")
    found += submodule_findings(llama_pin()[0], git("ls-files", "-s", "third_party/llama.cpp"))
    if not re.search(r"(?m)^distributionSha256Sum=[0-9a-f]{64}\s*$", read("gradle/wrapper/gradle-wrapper.properties")):
        found.append("gradle-wrapper.properties: distributionSha256Sum is missing")
    for f in ("buildscript-gradle.lockfile", "goze/gradle.lockfile"):
        if not (ROOT / f).is_file():
            found.append(f"{f} is missing")
    for f in sorted((ROOT / ".github/workflows").glob("*.y*ml")):
        found += action_findings(f.name, f.read_text(encoding="utf-8"))
    return found


# llama.cpp advisories for a part of it that Goze does not build, and that part. Such an advisory does not block a release
# while the gate can see that the part is not built: no build file turns it on (check 7) and no native library in the
# package contains its code (check 12). Otherwise it counts as serious again.
NOT_BUILT = {
    "CVE-2026-155920": "ggml-rpc",  # rpc_server::deserialize_tensor, the server of the RPC backend
    "CVE-2026-158483": "ggml-rpc",
}
# Part: (a build file turns it on, its code in a native library)
PARTS = {"ggml-rpc": (re.compile(r"(?i)GGML_RPC\b[^\n]*\b(?:ON|TRUE|YES|1)\b"),
                      re.compile(rb"ggml_backend_rpc|rpc_server|RPC_CMD_"))}
BUILD_FILES = ("goze/src/main/cpp/CMakeLists.txt", "goze/build.gradle", "fdroid/core.goze.yml")


def advisory_split(ids, build_text):
    """llama.cpp advisory ids, the build files' text -> (serious, not built)."""
    serious, not_built = [], []
    for i in ids:
        part = NOT_BUILT.get(i)
        if part and not PARTS[part][0].search(build_text):
            not_built.append(f"not built: llama.cpp {i} ({part})")
        else:
            serious.append(f"llama.cpp: {i}")
    return serious, not_built


def part_code_findings(name, data):
    """A native library with the code of a part that NOT_BUILT says is not built."""
    found = []
    for part, (_, code) in PARTS.items():
        if code.search(data):
            ids = ", ".join(sorted(i for i, p in NOT_BUILT.items() if p == part))
            found.append(f"{name}: contains {part} code" + (f", so {ids} apply" if ids else ""))
    return found


def vulnerabilities():
    """(critical or high, notes, error)"""
    exe = tool("osv-scanner")
    if not exe:
        return [], [], missing("osv-scanner")
    r = run([exe, "scan", "source", "--format=json", "--lockfile", ROOT / "buildscript-gradle.lockfile",
             "--lockfile", ROOT / "goze/gradle.lockfile"])
    if r.returncode not in (0, 1):
        return [], [], f"osv-scanner failed (exit {r.returncode}); it needs network"
    serious, others = [], []
    for res in json.loads(r.stdout).get("results") or []:
        for p in res["packages"]:
            for g in p.get("groups") or []:
                score = g.get("max_severity")  # no score: treated as serious until someone has looked at it
                line = f"{p['package']['name']} {p['package']['version']}: {g['ids'][0]} ({score or 'no score'})"
                (serious if float(score or 10) >= 7 else others).append(line)
    others = [f"medium/low: {o}" for o in others]
    error = None
    try:
        body = json.dumps({"commit": llama_pin()[0]}).encode()
        # Fixed address; only the public llama.cpp commit is sent.
        # nosemgrep: python.lang.security.audit.dynamic-urllib-use-detected.dynamic-urllib-use-detected
        with urllib.request.urlopen("https://api.osv.dev/v1/query", body, timeout=30) as q:
            ids = [v["id"] for v in json.load(q).get("vulns") or []]
        build = "\n".join(read(f) for f in BUILD_FILES if (ROOT / f).is_file())
        found, not_built = advisory_split(ids, build)
        serious += found
        others += not_built
    except (OSError, ValueError) as e:
        error = f"llama.cpp advisories could not be read ({type(e).__name__})"
    return sorted(set(serious)), sorted(set(others)), error


def check_dependencies(report):
    serious, others, error = vulnerabilities()
    report.outcome("7 Known vulnerabilities", serious, error, others)
    report.outcome("7 Pinned sources", pin_findings())


def license_findings(names):
    found = [f"{f} is missing" for f in ("LICENSE", "NOTICE", "THIRD_PARTY_NOTICES.md") if f not in names]
    if found:
        return found
    if "Apache License" not in read("LICENSE")[:400]:
        found.append("LICENSE is not the Apache License")
    notice, third = read("NOTICE"), read("THIRD_PARTY_NOTICES.md")
    for name, spdx, _, text in COMPONENTS:
        if text not in names:
            found.append(f"{name}: license text {text} is missing")
        found += [f"{title} does not mention {name}" for title, content in (("NOTICE", notice),
                  ("THIRD_PARTY_NOTICES.md", third)) if name not in content]
        if spdx not in third:
            found.append(f"THIRD_PARTY_NOTICES.md does not name the license {spdx}")
    if (llama_pin()[0] or "?") not in notice:
        found.append("NOTICE names another llama.cpp commit than CMakeLists.txt")
    for line in read("goze/gradle.lockfile").splitlines():
        lib, _, confs = line.partition("=")
        if not line.startswith("#") and lib != "empty" and "releaseRuntimeClasspath" in confs.split(",") \
                and ":".join(lib.split(":")[:2]) not in third:
            found.append(f"{lib} ships in the app but is not in THIRD_PARTY_NOTICES.md")
    return found


def check_sast(report):
    exe = tool("semgrep")
    if not exe:
        report.add("9 Static analysis", NOT_VERIFIED, missing("semgrep"))
        return
    args = [exe, "scan", "--metrics=off", "--disable-version-check", "--json", "--quiet"]
    for c in SEMGREP_CONFIGS:
        args += ["--config", c]
    r = run([*args, "."], env={**os.environ, "PYTHONUTF8": "1", "SEMGREP_SEND_METRICS": "off"})
    try:
        out = json.loads(r.stdout)
    except ValueError:
        report.add("9 Static analysis", NOT_VERIFIED, f"semgrep failed (exit {r.returncode}); it needs network for its rules")
        return
    found = [f"{x['path'].replace(os.sep, '/')}:{x['start']['line']}: {x['check_id'].split('.')[-1]}"
             for x in out["results"] if x["extra"]["severity"] in ("ERROR", "WARNING", "HIGH", "CRITICAL")
             and x["check_id"].split(".")[-1] not in SEMGREP_EXCLUDED]
    errors = [e for e in out.get("errors") or [] if e.get("level") == "error"]
    scanned = len(out["paths"]["scanned"])
    report.outcome("9 Static analysis", found, f"semgrep: {len(errors)} errors, {scanned} files" if errors or not scanned
                   else None, f"{scanned} files")


def gradle(*tasks):
    start = [ROOT / "gradlew.bat"] if os.name == "nt" else ["sh", ROOT / "gradlew"]
    r = run([*start, "--console=plain", "-q", *tasks])
    lines = [s.strip() for s in r.stderr.splitlines() if s.strip() and not s.startswith("warning")]
    # When one library cannot be resolved, Gradle first lists every locked one as unresolved: the cause goes on top.
    return r.returncode, sorted(lines, key=lambda s: "part of the dependency lock state" in s)


def check_languages(report):
    """INTERNATIONALIZATION_RULES.md, the part that needs no phone."""
    for name, check in i18n.CHECKS:
        report.outcome("14 " + name, i18n.findings(check, ROOT))


def check_phone(report):
    failed, missing = i18n.check_device(ROOT)
    report.outcome("14 Languages: checked on a phone", failed, "; ".join(missing), f"{len(i18n.DEVICE_CHECKS)} checks")


def check_tests(report):
    r = run([sys.executable, "-m", "unittest", "discover", "-s", "scripts/tests"])
    report.add("11 Tests: release gate", FAIL if r.returncode else PASS,
               r.stderr.strip().splitlines()[-SHOWN:] if r.returncode else ())
    check_languages(report)
    results = ROOT / "goze/build/test-results/testDebugUnitTest"
    shutil.rmtree(results, ignore_errors=True)
    code, errors = gradle(":goze:testDebugUnitTest")
    suites = [ET.parse(f).getroot() for f in results.glob("*.xml")]  # nosemgrep: python.lang.security.use-defused-xml-parse.use-defused-xml-parse
    count = sum(int(s.get("tests")) for s in suites)
    bad = sum(int(s.get("failures")) + int(s.get("errors")) for s in suites)
    passed = code == 0 and count and not bad
    report.add("11 Tests: unit tests", PASS if passed else FAIL,
               f"{count} tests" if passed else errors or f"{count} tests, {bad} failed")


def version():
    g = read("goze/build.gradle")
    return re.search(r"versionName '([^']+)'", g).group(1), re.search(r"versionCode (\d+)", g).group(1)


def elf_sections(data):
    """Section names of a 64-bit little-endian ELF file."""
    off, = struct.unpack_from("<Q", data, 0x28)
    size, count, names = struct.unpack_from("<HHH", data, 0x3A)
    if not count:
        return []
    table, = struct.unpack_from("<Q", data, off + names * size + 0x18)
    out = []
    for i in range(count):
        n, = struct.unpack_from("<I", data, off + i * size)
        out.append(data[table + n:data.index(b"\0", table + n)].decode("latin-1"))
    return out


APK_ENTRIES = ["AndroidManifest.xml", "resources.arsc", "classes*.dex", "res/*", "lib/arm64-v8a/lib*.so",
               "assets/licenses/*", "assets/packages/*", "assets/phrases/*.json", "assets/fonts/*",
               "META-INF/com/android/build/gradle/app-metadata.properties", "META-INF/version-control-info.textproto"]
LOCAL_PATH = re.compile(rb"(?i)[a-z]:[\\/]+(?:users|projects|work|src)[\\/][ -~]|/home/[a-z0-9._-]+/|/users/[a-z0-9._-]+/")
# Folder or file in the APK → where its content comes from
SOURCES = {"assets/phrases/": "translate/src/main/assets/phrases/", "assets/packages/": "ask/src/main/assets/packages/",
           "assets/fonts/": "theme/assets/fonts/", "assets/licenses/Apache-2.0.txt": "LICENSE",
           "assets/licenses/NOTICE": "NOTICE", "assets/licenses/": "licenses/"}


def source_of(entry):
    for prefix, source in SOURCES.items():
        if entry.startswith(prefix):
            return source + entry[len(prefix):] if prefix.endswith("/") else source
    return None


def apk_findings(apk, patterns):
    found = []
    here = {str(ROOT).encode(), ROOT.as_posix().encode()}
    with zipfile.ZipFile(apk) as z:
        if z.testzip():
            found.append(f"{z.testzip()}: damaged entry")
        names = z.namelist()
        for n in names:
            data = z.read(n)
            if not any(fnmatch.fnmatch(n, p) for p in APK_ENTRIES):
                found.append(f"{n}: unexpected file in the package")
            if LOCAL_PATH.search(data) or any(h in data for h in here):
                found.append(f"{n}: path of the build machine")
            found += [f"{n}: {h}" for h in private_hits(data.decode("latin-1"), patterns)]
            if n.endswith(".so"):
                found += part_code_findings(n, data)
            if n.endswith(".so") and any(s.startswith(".debug") or s == ".symtab" for s in elf_sections(data)):
                found.append(f"{n}: debug symbols")
            if n.endswith(".dex") and re.search(rb"(Check|Benchmark)Activity", data):
                found.append(f"{n}: debug-only screen")
            source = source_of(n)
            if source and (not (ROOT / source).is_file() or
                           (ROOT / source).read_bytes().replace(b"\r\n", b"\n") != data.replace(b"\r\n", b"\n")):
                found.append(f"{n}: differs from {source}")
    texts = {"assets/licenses/NOTICE"} | {"assets/licenses/" + c[3][9:] for c in COMPONENTS if c[3].startswith("licenses/")}
    return found + [f"{t}: license text missing from the package" for t in sorted(texts - set(names))]


def sbom(name, code):
    parts = []
    for title, spdx, purl, _ in COMPONENTS:
        c = {"type": "library", "name": title, "licenses": [{"license": {"id": spdx}}]}
        if purl:
            c["purl"] = purl.format(commit=llama_pin()[0])
        parts.append(c)
    return {"bomFormat": "CycloneDX", "specVersion": "1.5", "version": 1,
            "metadata": {"component": {"type": "application", "name": "core.goze", "version": f"{name} ({code})",
                                       "licenses": [{"license": {"id": "Apache-2.0"}}]}},
            "components": parts}


def check_package(report, patterns, dirty):
    """Steps 10, 12 and 13."""
    built = ROOT / "goze/build/outputs/apk/release/goze-release-unsigned.apk"
    built.unlink(missing_ok=True)
    code, errors = gradle(":goze:assembleRelease")
    if code or not built.is_file():
        report.add("10 Release build", FAIL, errors or "no APK was produced")
        for n in ("12 Package contents", "13 Package integrity", "14 Languages: package"):
            report.add(n, NOT_VERIFIED, "no package")
        return
    report.add("10 Release build", PASS)
    name, number = version()
    shutil.rmtree(OUT, ignore_errors=True)
    OUT.mkdir(parents=True)
    apk = OUT / f"goze-{name}-unsigned.apk"
    shutil.copyfile(built, apk)
    with zipfile.ZipFile(apk) as z:
        leaks, error = scan_contents({f"{i}-{Path(n).name}": z.read(n) for i, n in enumerate(z.namelist())})
    report.outcome("12 Package contents", apk_findings(apk, patterns) + leaks, error,
                   f"{apk.name}, {apk.stat().st_size // 1000} KB")
    report.outcome("14 Languages: package", *i18n.check_apk(ROOT, apk), f"{len(i18n.registry(ROOT))} languages")
    bom = OUT / f"goze-{name}.cdx.json"
    bom.write_text(json.dumps(sbom(name, number), indent=2) + "\n", encoding="utf-8")
    sums = {f.name: sha256(f) for f in (apk, bom)}
    (OUT / "SHA256SUMS").write_text("".join(f"{h}  {n}\n" for n, h in sums.items()), encoding="utf-8")
    found = [] if sums[apk.name] == sha256(built) else ["the checked APK is not the one that was built"]
    if f"## [{name}]" not in read("CHANGELOG.md"):
        found.append(f"CHANGELOG.md has no entry for {name}")
    if not (ROOT / f"fastlane/metadata/android/en-US/changelogs/{number}.txt").is_file():
        found.append(f"store changelog {number}.txt is missing")
    report.outcome("13 Package integrity", found, "uncommitted changes: the package matches no commit" if dirty else None,
                   [f"{h}  {n}" for n, h in sums.items()])


def full(report):
    dirty = bool(git("status", "--porcelain").strip())
    patterns = private_patterns()
    data = check_files(report, patterns)
    check_history(report, patterns)
    check_metadata(report, data)
    check_dependencies(report)
    report.outcome("8 Licenses", license_findings(set(data)), None, f"{len(COMPONENTS)} third-party components")
    check_sast(report)
    check_package(report, patterns, dirty)
    check_tests(report)
    check_phone(report)
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "report.json").write_text(json.dumps({
        "commit": git("rev-parse", "HEAD").strip(), "clean": not dirty, "exit": report.exit_code(),
        "checks": [{"name": n, "status": s, "details": d} for n, s, d in report.rows]}, indent=2), encoding="utf-8")


# ---------------------------------------------------------------- hooks

def staged(report):
    patterns = private_patterns()
    names = [n for n in git("diff", "--cached", "--name-only", "--diff-filter=ACMR", "-z").split("\0") if n]
    data = {n: run(["git", "cat-file", "blob", ":" + n], binary=True).stdout for n in names}
    found = []
    for n, d in data.items():
        found += [f"{n}: {forbidden(n)}"] if forbidden(n) else []
        found += text_findings(n, d, patterns) + metadata_findings(n, d) + binary_findings(n, d)
        if re.search(rb"(?m)^(<{7} |>{7} )", d):
            found.append(f"{n}: merge conflict marker")
        if n.endswith(".py"):
            try:
                compile(d, n, "exec")
            except SyntaxError as e:
                found.append(f"{n}:{e.lineno}: syntax error")
    report.outcome("Staged files", found, None, f"{len(names)} files")
    report.outcome("Staged secrets", *scan_contents(data))
    report.outcome("Pinned sources", pin_findings())
    check_languages(report)


def message(report, path):
    text = Path(path).read_text(encoding="utf-8", errors="replace").split("# ------------------------ >8")[0]
    text = "\n".join(s for s in text.splitlines() if not s.startswith("#"))
    leaks, error = scan_contents({"message.txt": text.encode("utf-8")})
    report.outcome("Commit message", message_findings("message", text, private_patterns())
                   + ["message: " + x.rsplit(": ", 1)[-1] for x in leaks], error)


def hidden_address(address):
    """GitHub's own addresses: <id>+<login>@users.noreply.github.com, and noreply@github.com for merges on the site."""
    user, _, domain = address.lower().rpartition("@")
    return bool(user) and (domain == "users.noreply.github.com" or address.lower() == "noreply@github.com")


def push(report, lines):
    patterns = private_patterns()
    any_address = git("config", "--type=bool", "--get", "goze.allowPublicEmail", check=False).strip() == "true"
    for _, sha, remote, _ in (s.split() for s in lines if s.strip()):
        if set(sha) == {"0"}:
            continue  # the remote branch or tag is being deleted
        revs = [sha, "--not", "--remotes"]
        messages, files, count = history_findings(revs, patterns)
        leaks, error = gitleaks(["git", ".", "--log-opts=" + " ".join(revs)]) if count else ([], None)
        addresses = set(git("log", "--format=%ae%n%ce", *revs).split())
        if not any_address and not all(hidden_address(a) for a in addresses):
            messages.append("commit address is not a GitHub noreply address (see CONTRIBUTING.md)")
        report.outcome(f"Push to {remote}", messages + files + leaks, error, f"{count} new commits")
        if remote.startswith("refs/tags/v"):
            try:
                last = json.loads((OUT / "report.json").read_text(encoding="utf-8"))
            except (OSError, ValueError):
                last = {}
            commit = git("rev-parse", sha + "^{commit}").strip()
            passed = last.get("commit") == commit and last.get("clean") and last.get("exit") == 0
            report.outcome(f"Release gate for {remote[10:]}", [] if passed else
                           ["run python scripts/verify-release.py on this commit first; every check has to pass"])
    check_tests(report)


def main(argv=None):
    for stream in (sys.stdout, sys.stderr):
        if hasattr(stream, "reconfigure"):
            stream.reconfigure(encoding="utf-8", errors="replace")
    p = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    g = p.add_mutually_exclusive_group()
    g.add_argument("--staged", action="store_true", help="pre-commit hook")
    g.add_argument("--message", metavar="FILE", help="commit-msg hook")
    g.add_argument("--push", action="store_true", help="pre-push hook")
    a = p.parse_args(argv)
    report = Report()
    hook = a.staged or a.message or a.push
    if a.staged:
        staged(report)
    elif a.message:
        message(report, a.message)
    elif a.push:
        push(report, sys.stdin.read().splitlines())
    else:
        full(report)
    code = report.exit_code()
    states = [s for _, s, _ in report.rows]
    print(f"\n{'Hook check (not a release approval)' if hook else 'Release gate'}: {['PASS', 'FAIL', 'NOT VERIFIED'][code]}  ("
          + ", ".join(f"{states.count(s)} {s}" for s in (PASS, FAIL, NOT_VERIFIED, NA) if s in states) + ")")
    return code


if __name__ == "__main__":
    sys.exit(main())
