"""Tests of verify-signed-apk.py with APKs put together in memory and signed the way apksigner lays a signature out."""
import hashlib
import importlib.util
import io
import struct
import tempfile
import unittest
import zipfile
from contextlib import redirect_stdout
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
spec = importlib.util.spec_from_file_location("verify_signed_apk", ROOT / "scripts/verify-signed-apk.py")
vs = importlib.util.module_from_spec(spec)
spec.loader.exec_module(vs)

V2, V3 = 0x7109871A, 0xF05368C0


class Unseekable(io.RawIOBase):
    """A stream zipfile cannot seek in, so that it writes data descriptors."""

    def __init__(self):
        super().__init__()
        self.data = bytearray()

    def writable(self):
        return True

    def write(self, b):
        self.data += b
        return len(b)


def apk(*names, comment=b"", stream=None):
    """An unsigned APK: a compressed file, stored files (the last one ends in zero bytes), then names."""
    out = stream or io.BytesIO()
    with zipfile.ZipFile(out, "w") as z:
        z.writestr("AndroidManifest.xml", b"manifest " * 40, compress_type=zipfile.ZIP_DEFLATED)
        z.writestr("resources.arsc", b"arsc")
        z.writestr("assets/zeros.bin", b"data" + bytes(64))
        for n in names:
            z.writestr(n, b"x")
        z.comment = comment
    return bytes(out.data) if stream else out.getvalue()


def field(b):
    return struct.pack("<I", len(b)) + b


def scheme(*certs):
    """The value of a v2 or v3 signature: one signer per certificate; digests, signatures and key are empty."""
    signed_data = (field(b"") + field(field(c)) + field(b"") for c in certs)
    return field(b"".join(field(field(s) + field(b"") + field(b"")) for s in signed_data))


def sign(data, *values):
    """data with zero padding up to 4 KiB and an APK Signing Block of the (id, value) pairs before its central
    directory."""
    body = b"".join(struct.pack("<QI", len(v) + 4, k) + v for k, v in values)
    block = struct.pack("<Q", len(body) + 24) + body + struct.pack("<Q", len(body) + 24) + vs.MAGIC
    end = vs.end_record(data)
    offset_cd = struct.unpack_from("<I", data, end + 16)[0]
    padding = bytes(-offset_cd % 4096)
    moved = struct.pack("<I", offset_cd + len(padding) + len(block))
    return data[:offset_cd] + padding + block + data[offset_cd:end + 16] + moved + data[end + 20:]


class VerifySignedApk(unittest.TestCase):
    def setUp(self):
        d = tempfile.TemporaryDirectory()
        self.addCleanup(d.cleanup)
        self.dir = Path(d.name)

    def file(self, name, data):
        (self.dir / name).write_bytes(data)
        return str(self.dir / name)

    def main(self, *args):
        out = io.StringIO()
        with redirect_stdout(out):
            code = vs.main(list(args))
        return code, out.getvalue()

    def test_signed_apk_is_the_unsigned_one_plus_its_block(self):
        cases = {"plain": apk(), "comment": apk("lib/x.so", comment=b"a zip comment"),
                 "data descriptors": apk(stream=Unseekable())}
        self.assertTrue(zipfile.ZipFile(io.BytesIO(cases["data descriptors"])).infolist()[0].flag_bits & 8)
        for case, unsigned in cases.items():
            with self.subTest(case):
                signed = self.file("s.apk", sign(unsigned, (V2, scheme(b"cert")), (V3, scheme(b"cert"))))
                code, out = self.main(signed, self.file("u.apk", unsigned), "--out", str(self.dir / "bare.apk"))
                self.assertEqual(code, 0, out)
                self.assertIn("(v2, v3)", out)
                self.assertIn(f"signer certificate SHA-256: {hashlib.sha256(b'cert').hexdigest()}", out)
                self.assertIn(f"without the signature block: SHA-256 {hashlib.sha256(unsigned).hexdigest()}", out)
                self.assertEqual((self.dir / "bare.apk").read_bytes(), unsigned)

    def test_each_scheme_shows_its_certificate_when_they_differ(self):
        code, out = self.main(self.file("s.apk", sign(apk(), (V2, scheme(b"old")), (V3, scheme(b"new")))))
        self.assertEqual(code, 0, out)
        self.assertIn(f"(v2): {hashlib.sha256(b'old').hexdigest()}", out)
        self.assertIn(f"(v3): {hashlib.sha256(b'new').hexdigest()}", out)

    def test_jar_signature_fails(self):
        jar = apk("META-INF/MANIFEST.MF", "META-INF/CERT.SF", "META-INF/CERT.RSA")
        code, out = self.main(self.file("s.apk", sign(jar, (V2, scheme(b"cert")))), self.file("u.apk", apk()))
        self.assertEqual(code, 1, out)
        self.assertIn("--v1-signing-enabled false", out)
        self.assertIn("u.apk: no", out)

    def test_another_apk_fails(self):
        code, out = self.main(self.file("s.apk", sign(apk(), (V2, scheme(b"cert")))), self.file("u.apk", apk("x")))
        self.assertEqual(code, 1, out)
        self.assertIn("is not", out)

    def test_apk_without_signature_fails(self):
        for data, reason in ((apk(), "no APK Signing Block"), (sign(apk(), (0x42726577, bytes(8))), "no v2 or v3")):
            with self.subTest(reason):
                code, out = self.main(self.file("s.apk", data))
                self.assertEqual(code, 1, out)
                self.assertIn(reason, out)

    def test_broken_files_cannot_be_read(self):
        good = sign(apk(), (V2, scheme(b"cert")))
        start, offset_cd, _ = vs.split(good)
        files_end = vs.entries_end(good, start)
        size_at = offset_cd - 24
        broken = {"not a zip": b"not an APK", "cut": good[:-30],
                  "block size": good[:size_at] + struct.pack("<Q", 10 ** 9) + good[size_at + 8:],
                  "padding": good[:files_end] + b"\1" + good[files_end + 1:],
                  "signer": sign(apk(), (V2, field(field(b"\xff\xff"))))}
        for case, data in broken.items():
            with self.subTest(case):
                code, out = self.main(self.file("b.apk", data))
                self.assertEqual(code, 2, out)

    def test_out_never_overwrites_an_input(self):
        signed = self.file("s.apk", sign(apk(), (V2, scheme(b"cert"))))
        before = Path(signed).read_bytes()
        code, out = self.main(signed, "--out", signed)
        self.assertEqual(code, 2, out)
        self.assertEqual(Path(signed).read_bytes(), before)


if __name__ == "__main__":
    unittest.main()
