"""Arayüz çevirisini values-xx/strings.xml dosyalarına yazar.

Kullanım: python araclar/ceviri_ekle.py KOD ceviri.json
  ceviri.json: {"anahtar": "çevrilmiş metin", ...}  (düz metin; Android kaçışlarını araç yapar)

Her anahtar İngilizcesinin bulunduğu res klasörüne (goze/, ask/, translate/) gider; var olan çeviriler korunur,
gelenler üzerine yazar. Denetim: bilinmeyen anahtar, yer tutucu (%1$s…) ve HTML etiketi İngilizceyle aynı olmalı.
Dil tamamlanınca Dil.ARAYUZ'a ve res/xml/diller.xml'e eklenir (seçicide görünür). Kapsam: araclar/dil_kapsami.py.
"""
import json
import re
import sys
import xml.etree.ElementTree as ET  # yalnız deponun kendi dosyaları. nosemgrep: python.lang.security.use-defused-xml.use-defused-xml
from pathlib import Path

KOK = Path(__file__).resolve().parent.parent
RES = ["goze/src/main/res", "ask/src/main/res", "translate/src/main/res"]
KLASOR_KODU = {"id": "in", "he": "iw", "yi": "ji"}
ETIKET = {"tl": "fil"}  # Dil.etiket ile aynı: diller.xml'de Android'in kodu
YER = re.compile(r"%(?:\d+\$)?(?:\.\d+)?[sdf]")
ETIKET = re.compile(r"<[^>]+>")


def coz(ham):
    """XML'den okunan Android metnini düz metne çevirir (kaçışları açar)."""
    return re.sub(r"\\(.)", lambda m: {"n": "\n", "t": "\t"}.get(m.group(1), m.group(1)), ham)


def kacis(s):
    s = s.replace("\\", "\\\\").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    s = s.replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n").replace("\t", "\\t")
    if s[:1] in ("@", "?"):
        s = "\\" + s
    return s


def satir(anahtar, metin):
    bicim = ' formatted="false"' if "%" in metin and not re.search(r"%\d+\$", metin) else ""
    return '    <string name="%s"%s>%s</string>\n' % (anahtar, bicim, kacis(metin))


def oku(yol):
    """Sıralı (anahtar, ham XML satırı, düz metin) listesi."""
    if not yol.exists():
        return []
    metin = yol.read_text(encoding="utf-8")
    sonuc = []
    for e in ET.fromstring(metin.encode("utf-8")):
        if e.tag == "string":
            sonuc.append((e.get("name"), coz(e.text or "")))
    return sonuc


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    kod, dosya = sys.argv[1], Path(sys.argv[2])
    gelen = json.loads(dosya.read_text(encoding="utf-8"))
    klasor = "values-" + KLASOR_KODU.get(kod, kod)

    ingilizce = {}  # anahtar -> (res, düz metin)
    sira = {r: [] for r in RES}
    for r in RES:
        for k, m in oku(KOK / r / "values/strings.xml"):
            ingilizce[k] = (r, m)
            sira[r].append(k)

    hata = []
    for k, m in gelen.items():
        if k not in ingilizce:
            hata.append(f"bilinmeyen anahtar: {k}")
            continue
        en = ingilizce[k][1]
        if sorted(YER.findall(en)) != sorted(YER.findall(m)):
            hata.append(f"{k}: yer tutucular İngilizceyle tutmuyor: {m!r}")
        if sorted(ETIKET.findall(en)) != sorted(ETIKET.findall(m)):
            hata.append(f"{k}: HTML etiketleri İngilizceyle tutmuyor: {m!r}")
        if not m.strip():
            hata.append(f"{k}: boş")
    if hata:
        print("\n".join(hata))
        return 1

    eksik = 0
    for r in RES:
        yol = KOK / r / klasor / "strings.xml"
        var = dict(oku(yol))
        var.update({k: v for k, v in gelen.items() if ingilizce[k][0] == r})
        satirlar = [satir(k, var[k]) for k in sira[r] if k in var]
        eksik += sum(1 for k in sira[r] if k not in var)
        if not satirlar:
            continue
        yol.parent.mkdir(parents=True, exist_ok=True)
        yol.write_text('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + "".join(satirlar) + "</resources>\n",
                       encoding="utf-8", newline="\n")
    print(f"{kod}: {len(gelen)} dizgi yazıldı, eksik {eksik}")

    if eksik == 0:
        etkinlestir(kod)
    return 0


def etkinlestir(kod):
    """Dili seçiciye (Dil.ARAYUZ, KODLAR sırasıyla) ve Android 13+ dil listesine (diller.xml) ekler."""
    dil_java = KOK / "tema/java/core/goze/tema/Dil.java"
    java = dil_java.read_text(encoding="utf-8")
    kodlar = re.findall(r'"([^"]+)"', re.search(r"KODLAR\s*=\s*\{([^}]*)\}", java).group(1))
    m = re.search(r"(ARAYUZ\s*=\s*\{)([^}]*)(\})", java)
    arayuz = re.findall(r'"([^"]+)"', m.group(2))
    if kod in arayuz:
        return
    arayuz = [k for k in kodlar if k in arayuz or k == kod]
    java = java[:m.start(2)] + ", ".join(f'"{k}"' for k in arayuz) + java[m.end(2):]
    dil_java.write_text(java, encoding="utf-8", newline="\n")
    xml = KOK / "goze/src/main/res/xml/diller.xml"
    x = xml.read_text(encoding="utf-8")
    bas = x.index("<locale ")
    son = x.index("</locale-config>")
    girinti = "    "
    x = x[:bas] + "".join(f'<locale android:name="{ETIKET.get(k, k)}" />\n{girinti}' for k in arayuz).rstrip() + "\n" + x[son:]
    xml.write_text(x, encoding="utf-8", newline="\n")
    print(f"{kod}: seçiciye eklendi ({len(arayuz)} dil)")


if __name__ == "__main__":
    sys.exit(main())
