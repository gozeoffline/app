"""Goze dil kapsamı: her işlevin Dil.KODLAR'daki dilleri ne kadar karşıladığını gösterir.

Kullanım: python araclar/dil_kapsami.py   (depo kökünden ya da herhangi bir yerden)

İşlevler: arayüz (values-xx/strings.xml, üç res klasörü), Çevir (Dil.KODLAR'dan, hep tam), Köprü ifadeleri
(phrases/emergency.json "text"), Sor'un gömülü paketi (manifest.json "translations"), mağaza metni (fastlane).
Çıkış kodu 1: Dil.ARAYUZ'daki bir dilin arayüzü eksikse, ARAYUZ ile res/xml/diller.xml uyuşmuyorsa ya da bir
çevirinin yer tutucuları (%1$s…) İngilizceyle tutmuyorsa.
"""
import json
import re
import sys
import xml.etree.ElementTree as ET  # yalnız deponun kendi dosyaları. nosemgrep: python.lang.security.use-defused-xml.use-defused-xml
from pathlib import Path

KOK = Path(__file__).resolve().parent.parent
RES = ["goze/src/main/res", "ask/src/main/res", "translate/src/main/res"]
# Android kaynak klasörü eski kodu ister.
KLASOR_KODU = {"id": "in", "he": "iw", "yi": "ji"}
ETIKET = {"tl": "fil"}  # Dil.etiket ile aynı: diller.xml'de Android'in kodu
YER = re.compile(r"%(?:\d+\$)?(?:\.\d+)?[sdf]")


def dizi(java, ad):
    m = re.search(ad + r"\s*=\s*\{([^}]*)\}", java)
    return re.findall(r'"([^"]+)"', m.group(1)) if m else []


def dizgiler(yol):
    if not yol.exists():
        return {}
    # nosemgrep: python.lang.security.use-defused-xml-parse.use-defused-xml-parse
    return {e.get("name"): (e.text or "") for e in ET.parse(yol).getroot() if e.tag == "string"}


def paket_durumu(paket, c):
    """Sor paketinin çevirisi: "tam", "yarım" ya da "-"."""
    if not c:
        return "-"
    tam = (c.get("name") and c.get("description")
           and set(c.get("welcome", {})) >= set(paket["welcome"])
           and len(c.get("suggestions", [])) == len(paket["suggestions"])
           and len(c.get("cards", [])) == len(paket.get("cards", [])))
    return "tam" if tam else "yarım"


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    java = (KOK / "tema/java/core/goze/tema/Dil.java").read_text(encoding="utf-8")
    kodlar, adlar, arayuz = dizi(java, "KODLAR"), dizi(java, "INGILIZCE"), dizi(java, "ARAYUZ")
    sorun = []

    ingilizce = {}
    for r in RES:
        ingilizce.update(dizgiler(KOK / r / "values/strings.xml"))

    ifadeler = json.loads((KOK / "translate/src/main/assets/phrases/emergency.json").read_text(encoding="utf-8"))
    tum_ifade = [f for b in ifadeler["categories"] for f in b["phrases"]]
    paket = json.loads((KOK / "ask/src/main/assets/packages/emergency/manifest.json").read_text(encoding="utf-8"))
    paket_ceviri = paket.get("translations", {})
    magaza = [d.name for d in (KOK / "fastlane/metadata/android").iterdir() if d.is_dir()]

    diller_xml = (KOK / "goze/src/main/res/xml/diller.xml").read_text(encoding="utf-8")
    xml_dilleri = re.findall(r'android:name="([^"]+)"', diller_xml)
    if sorted(xml_dilleri) != sorted(ETIKET.get(k, k) for k in arayuz):
        sorun.append(f"res/xml/diller.xml {xml_dilleri} ile Dil.ARAYUZ {arayuz} uyuşmuyor")

    print(f"{'dil':<4} {'ad':<11} {'arayüz':>12} {'çevir':>6} {'köprü':>8} {'sor paketi':>11} {'mağaza':>7}")
    toplam = {"arayuz": 0, "kopru": 0, "paket": 0, "magaza": 0}
    for kod, ad in zip(kodlar, adlar):
        klasor = "values-" + KLASOR_KODU.get(kod, kod)
        ceviri = {}
        for r in RES:
            ceviri.update(dizgiler(KOK / r / klasor / "strings.xml"))
        if kod == "en":
            ceviri = ingilizce
        var = [k for k in ingilizce if k in ceviri]
        for k in var:
            if sorted(YER.findall(ingilizce[k])) != sorted(YER.findall(ceviri[k])):
                sorun.append(f"{kod}: '{k}' yer tutucuları İngilizceyle tutmuyor")
        if kod in arayuz and len(var) < len(ingilizce):
            sorun.append(f"{kod} Dil.ARAYUZ'da ama arayüzde {len(ingilizce) - len(var)} dizgi eksik")
        kopru = sum(1 for f in tum_ifade if f["text"].get(kod))
        for b in ifadeler["categories"]:
            if kopru and not b["title"].get(kod):
                sorun.append(f"{kod}: Köprü bölüm başlığı eksik: {b['id']}")
        p = "tam" if kod == "en" else paket_durumu(paket, paket_ceviri.get(kod))
        m = "var" if any(d == kod or d.startswith(kod + "-") for d in magaza) else "-"
        toplam["arayuz"] += len(var) == len(ingilizce)
        toplam["kopru"] += kopru == len(tum_ifade)
        toplam["paket"] += p == "tam"
        toplam["magaza"] += m != "-"
        isaret = "*" if kod in arayuz else " "
        print(f"{kod:<4} {ad:<11} {len(var):>5}/{len(ingilizce)}{isaret:<1} {'tam':>6} "
              f"{kopru:>3}/{len(tum_ifade):<3} {p:>11} {m:>7}")
    n = len(kodlar)
    denetlenen = ifadeler.get("reviewed", [])
    print(f"\nKöprü ifadelerini insanın denetlediği diller: {', '.join(denetlenen)} "
          f"(ötekiler uygulamada \"Makine çevirisi\" etiketiyle)")
    print(f"\nTam olan: arayüz {toplam['arayuz']}/{n}, Çevir {n}/{n}, Köprü {toplam['kopru']}/{n}, "
          f"Sor paketi {toplam['paket']}/{n}, mağaza {toplam['magaza']}/{n}.  * = seçicide (Dil.ARAYUZ)")
    for s in sorun:
        print("SORUN:", s)
    return 1 if sorun else 0


if __name__ == "__main__":
    sys.exit(main())
