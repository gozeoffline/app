#!/usr/bin/env python3
"""Checks that a signed Goze APK is the release gate's unsigned APK plus a signature, and shows who signed it.

    python scripts/verify-signed-apk.py SIGNED.apk [UNSIGNED.apk] [--out FILE]

The release gate builds an unsigned APK, and GitHub attests the provenance of that file (docs/releasing.md). Signing
it with apksigner and --v1-signing-enabled false only puts an APK Signing Block, after zero padding up to a 4 KiB
boundary, in front of the central directory: every file in the APK and the central directory stay as they were. This
script takes the padding and the block out again and prints
the SHA-256 of what is left. That is the digest the attestation names; with UNSIGNED it has to be that very file, and
--out writes it, for `gh attestation verify`. It also prints the SHA-256 of each signer's certificate: what
`apksigner verify --print-certs` and keytool show and what F-Droid's AllowedAPKSigningKeys lists.

It does not check the signature itself: Android does that when it installs the APK, and so does `apksigner verify`.
Exit code: 0 the APK is an unsigned APK plus a signature block (and the same as UNSIGNED), 1 it is not, 2 a file could
not be read as an APK.
"""
import argparse
import hashlib
import io
import re
import struct
import sys
import zipfile
from pathlib import Path

MAGIC = b"APK Sig Block 42"
SCHEMES = {0x7109871A: "v2", 0xF05368C0: "v3", 0x1B93AD61: "v3.1"}
JAR_SIGNATURE = re.compile(r"(?i)^META-INF/(?:MANIFEST\.MF|[^/]+\.(?:SF|RSA|DSA|EC)|SIG-[^/]*)$")


class NotAnApk(Exception):
    pass


def end_record(data):
    """Offset of the zip end record: the last one whose comment reaches the end of the file."""
    low, high = max(0, len(data) - 22 - 0xFFFF), len(data)
    while (i := data.rfind(b"PK\x05\x06", low, high)) >= 0:
        if i + 22 <= len(data) and struct.unpack_from("<H", data, i + 20)[0] == len(data) - i - 22:
            return i
        high = i + 3
    raise NotAnApk("no zip end record")


def split(data):
    """(start of the APK Signing Block or None, offset of the central directory, offset of the end record)."""
    end = end_record(data)
    size_cd, offset_cd = struct.unpack_from("<II", data, end + 12)
    if offset_cd + size_cd != end:
        raise NotAnApk("the central directory does not end at the end record (zip64 or extra data)")
    if offset_cd < 32 or data[offset_cd - 16:offset_cd] != MAGIC:
        return None, offset_cd, end
    size = struct.unpack_from("<Q", data, offset_cd - 24)[0]
    start = offset_cd - size - 8
    if start < 0 or size < 24 or struct.unpack_from("<Q", data, start)[0] != size:
        raise NotAnApk("broken APK Signing Block")
    return start, offset_cd, end


def entries_end(data, start):
    """Where the last file of the APK ends: apksigner puts zero padding after it, so that the block starts on a 4 KiB
    boundary. Every byte from there to the block has to be zero."""
    last = 0
    for info in zipfile.ZipFile(io.BytesIO(data)).infolist():
        at = info.header_offset
        if data[at:at + 4] != b"PK\x03\x04":
            raise NotAnApk(f"no local header for {info.filename}")
        name, extra = struct.unpack_from("<HH", data, at + 26)
        stop = at + 30 + name + extra + info.compress_size
        if info.flag_bits & 8:  # a data descriptor follows the data, with or without its signature
            stop += 16 if data[stop:stop + 4] == b"PK\x07\x08" else 12
        last = max(last, stop)
    if last > start or data[last:start].strip(b"\0"):
        raise NotAnApk("bytes other than padding between the files of the APK and the APK Signing Block")
    return last


def pairs(data, start, offset_cd):
    """{id: value} of the APK Signing Block."""
    found, i, stop = {}, start + 8, offset_cd - 24
    while i < stop:
        if i + 12 > stop:
            raise NotAnApk("broken APK Signing Block")
        length, key = struct.unpack_from("<QI", data, i)
        if length < 4 or i + 8 + length > stop:
            raise NotAnApk("broken APK Signing Block")
        found[key] = data[i + 12:i + 8 + length]
        i += 8 + length
    return found


def prefixed(buf, i):
    """(the field at i that starts with its 32-bit length, the offset after it)."""
    if i + 4 > len(buf):
        raise NotAnApk("broken signer")
    n = struct.unpack_from("<I", buf, i)[0]
    if i + 4 + n > len(buf):
        raise NotAnApk("broken signer")
    return buf[i + 4:i + 4 + n], i + 4 + n


def certificates(value):
    """SHA-256 of the first certificate of every signer of a v2, v3 or v3.1 signature."""
    signers, _ = prefixed(value, 0)
    found, i = [], 0
    while i < len(signers):
        signer, i = prefixed(signers, i)
        signed, _ = prefixed(signer, 0)
        _, j = prefixed(signed, 0)  # digests
        certs, _ = prefixed(signed, j)
        cert, _ = prefixed(certs, 0)
        found.append(hashlib.sha256(cert).hexdigest())
    return found


def check(signed, unsigned=None, out=None):
    data = Path(signed).read_bytes()
    start, offset_cd, end = split(data)
    print(signed)
    print(f"  SHA-256: {hashlib.sha256(data).hexdigest()}")
    if start is None:
        print("  FAIL: no APK Signing Block: the APK has no v2 or later signature")
        print("FAIL")
        return 1
    blocks = pairs(data, start, offset_cd)
    certs = {name: certificates(blocks[key]) for key, name in SCHEMES.items() if key in blocks}
    files_end = entries_end(data, start)
    print(f"  signature block: {offset_cd - start} bytes ({', '.join(certs) or 'no known signature scheme'}),"
          f" after {start - files_end} bytes of zero padding")
    if len({tuple(c) for c in certs.values()}) == 1:
        for c in next(iter(certs.values())):
            print(f"  signer certificate SHA-256: {c}")
    else:
        for name, found in certs.items():
            for c in found:
                print(f"  signer certificate SHA-256 ({name}): {c}")
    bare = data[:files_end] + data[offset_cd:end + 16] + struct.pack("<I", files_end) + data[end + 20:]
    print(f"  without the signature block: SHA-256 {hashlib.sha256(bare).hexdigest()}")
    failed = [] if certs else ["no v2 or v3 signature in the block"]
    jar = [n for n in zipfile.ZipFile(io.BytesIO(data)).namelist() if JAR_SIGNATURE.match(n)]
    if jar:
        failed.append(f"signing added JAR (v1) signature files ({', '.join(jar)}): "
                      "sign with --v1-signing-enabled false")
    if unsigned:
        same = Path(unsigned).read_bytes() == bare
        print(f"  same as {unsigned}: {'yes' if same else 'no'}")
        if not same:
            failed.append(f"without its signature block the APK is not {unsigned}")
    if out:
        Path(out).write_bytes(bare)
        print(f"  written: {out}")
    for f in failed:
        print(f"  FAIL: {f}")
    print("FAIL" if failed else "PASS")
    return 1 if failed else 0


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("signed", help="the signed APK")
    parser.add_argument("unsigned", nargs="?", help="the release gate's unsigned APK it has to be")
    parser.add_argument("--out", help="write the APK without its signature block to this file")
    args = parser.parse_args(argv)
    if args.out and Path(args.out).resolve() in {Path(p).resolve() for p in (args.signed, args.unsigned) if p}:
        print(f"{args.out}: --out would overwrite an input")
        return 2
    try:
        return check(args.signed, args.unsigned, args.out)
    except (OSError, NotAnApk, zipfile.BadZipFile, struct.error) as e:
        print(f"cannot be read as an APK: {e}")
        return 2


if __name__ == "__main__":
    sys.exit(main())
