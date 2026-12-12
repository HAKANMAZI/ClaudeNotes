"""Fiş metnini ayrıştırır: ürün, fiyat, para birimi, toplam, KDV, tarih.
Yapay zeka yok: Tesseract OCR + kurallar (regex)."""
import re, sys, subprocess

PARA = {"₺": "TRY", "TL": "TRY", "TRY": "TRY", "$": "USD", "USD": "USD",
        "€": "EUR", "EUR": "EUR", "£": "GBP", "GBP": "GBP", "IQD": "IQD", "د.ع": "IQD"}
SEMBOL = r"(₺|TL|TRY|\$|USD|€|EUR|£|GBP|IQD)"
SAYI = r"(\d{1,3}(?:[.\s]\d{3})*,\d{2}|\d+[.,]\d{2})"
FIYAT = re.compile(rf"(?:{SEMBOL}\s*)?[*#xX]?\s*{SAYI}\s*{SEMBOL}?\s*$")
ATLA = re.compile(r"TOPKDV|KDV|TOPLAM|TOTAL|ARA\s*TOP|NAK[İI]T|KRED[İI]|KART|PARA\s*ÜST|"
                  r"FİŞ\s*NO|FIS\s*NO|Z\s*NO|EKÜ|VERG[İI]|TARİH|SAAT|İNDİR", re.I)
TOPLAM = re.compile(r"\b(GENEL\s*)?TOPLAM\b|\bTOTAL\b", re.I)
KDV = re.compile(r"TOPKDV|TOP\s*KDV|KDV\s*TOP", re.I)
TARIH = re.compile(r"\b(\d{2}[./-]\d{2}[./-]\d{4})\b")


def sayiya(s):
    s = s.replace(" ", "")
    if "," in s:                      # Türk biçimi: 1.234,56
        s = s.replace(".", "").replace(",", ".")
    return float(s)


def ayristir(metin):
    sonuc = {"urunler": [], "toplam": None, "kdv": None, "tarih": None, "para": None}
    for satir in metin.splitlines():
        satir = satir.strip()
        if not satir:
            continue
        if not sonuc["tarih"] and (t := TARIH.search(satir)):
            sonuc["tarih"] = t.group(1)
        m = FIYAT.search(satir)
        if not m:
            continue
        sembol = m.group(1) or m.group(3)
        tutar = sayiya(m.group(2))
        if sembol and not sonuc["para"]:
            sonuc["para"] = PARA[sembol]
        if KDV.search(satir):
            sonuc["kdv"] = tutar
        elif TOPLAM.search(satir):
            sonuc["toplam"] = tutar
        elif not ATLA.search(satir):
            ad = re.sub(r"\s[%*#$&]?\s*\d{1,2}$", "", satir[:m.start()].strip()).strip(" .:-*")
            if len(re.sub(r"[^A-Za-zÇĞİÖŞÜçğıöşü]", "", ad)) >= 2:
                sonuc["urunler"].append({"ad": ad, "fiyat": tutar, "para": PARA.get(sembol)})
    sonuc["para"] = sonuc["para"] or "TRY"
    for u in sonuc["urunler"]:
        u["para"] = u["para"] or sonuc["para"]
    return sonuc


if __name__ == "__main__":
    metin = subprocess.run(["tesseract", sys.argv[1], "-", "-l", "tur", "--psm", "6"],
                           capture_output=True, text=True).stdout
    print(metin)
    r = ayristir(metin)
    for u in r["urunler"]:
        print(f"{u['ad']:<25} {u['fiyat']:>9.2f} {u['para']}")
    print("TOPLAM:", r["toplam"], "KDV:", r["kdv"], "Tarih:", r["tarih"], "Para:", r["para"])
