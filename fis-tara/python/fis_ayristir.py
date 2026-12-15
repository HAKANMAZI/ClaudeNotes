"""Fiş Tara - Python prototipi (uygulamadaki Kotlin kodunun aynısı).
Yapay zeka yok: otomatik kırpma + Tesseract OCR + kurallar (regex)."""
import re, sys, subprocess, itertools
import cv2, numpy as np

# ---------- 1) Fişi fotoğrafta bul ve kırp ----------
def bloklar(profil, esik):
    parca, bas = [], None
    for i, v in enumerate(list(profil) + [-1e9]):
        if v > esik and bas is None: bas = i
        if v <= esik and bas is not None: parca.append([bas, i]); bas = None
    return parca

def fis_araligi(sapma_prof, parlak_prof, esik):
    """Yazılı blokları bul; en yoğun bloğa, kâğıt kadar parlak komşuları ekle."""
    parca = bloklar(sapma_prof, esik)
    if not parca: return 0, len(sapma_prof)
    en = max(parca, key=lambda q: sapma_prof[q[0]:q[1]].sum())
    x1, x2 = en
    kagit = parlak_prof[x1:x2].mean()
    for p in sorted(parca, key=lambda q: abs(q[0] - en[0])):
        a, b = (x2, p[0]) if p[0] >= x2 else (p[1], x1)
        bosluk_kagit = b <= a or abs(parlak_prof[a:b].mean() - kagit) < 20
        blok_kagit = abs(parlak_prof[p[0]:p[1]].mean() - kagit) < 25     # tahta/metal değil
        if bosluk_kagit and blok_kagit:
            x1, x2 = min(x1, p[0]), max(x2, p[1])
    # Kâğıt gibi parlak kaldıkça kenarlara doğru genişlet (yazısız kâğıt kesilmesin)
    kagit_gibi = lambda v: v >= kagit - 25
    while x1 > 0 and kagit_gibi(parlak_prof[x1 - 1]): x1 -= 1
    while x2 < len(parlak_prof) and kagit_gibi(parlak_prof[x2]): x2 += 1
    return x1, x2

def fisi_bul(gri, pay=3):
    """Küçük resimde (alan ortalaması) arka plan deseni kaybolur, fişteki yazılar kalır."""
    H, W = gri.shape
    k = 200 / W
    s = cv2.resize(gri, (200, int(H * k)), interpolation=cv2.INTER_AREA).astype(np.float32)
    parlak = cv2.blur(s, (9, 9))
    sapma = np.abs(s - cv2.blur(s, (5, 5)))
    sut = sapma.mean(0)
    x1, x2 = fis_araligi(sut, parlak.mean(0), sut.max() * 0.4)
    sat = cv2.blur(sapma[:, x1:x2].mean(1)[:, None], (1, 9)).ravel()
    y1, y2 = fis_araligi(sat, parlak[:, x1:x2].mean(1), sat.max() * 0.25)
    x1, y1 = max(0, x1 - pay), max(0, y1 - pay)
    x2, y2 = min(200, x2 + pay), min(s.shape[0], y2 + pay)
    return int(x1 / k), int(y1 / k), int(x2 / k), int(y2 / k)

def hazirla(gri, pay=3, gen=1500, aci=0):
    x1, y1, x2, y2 = fisi_bul(gri, pay)
    ic = (x2 - x1) // 40                        # kenar çöpünü azalt
    kirp = gri[y1:y2, x1 + ic:x2 - ic]
    olcek = gen / kirp.shape[1]                       # yazı yeterince büyük olsun
    k = cv2.resize(kirp, None, fx=olcek, fy=olcek, interpolation=cv2.INTER_CUBIC)
    if aci:                                           # hafif eğik fişler için döndür
        h, w = k.shape
        k = cv2.warpAffine(k, cv2.getRotationMatrix2D((w / 2, h / 2), aci, 1), (w, h),
                           borderMode=cv2.BORDER_REPLICATE)
    return k, (x1, y1, x2, y2)

# ---------- 2) Metni ayrıştır ----------
TUTAR = re.compile(r"(?<![\d,.])(\d{1,3}(?:\.\d{3})+,\d{2}|\d+,\d{2})(?![\d])")
MIKTAR = re.compile(r"(\d+(?:[.,]\d+)?)\s*(ADET|AD|KG|GR|LT|PK)\b", re.I)
TOPLAM = re.compile(r"GENEL\s*TOPLAM|\bTOPLAM\b|\bTOTAL\b|\bTUTAR|KRED[İI]\s*KART|BR[ÜU]T|NAK[İI]T", re.I)
KDV = re.compile(r"KDV\s*TUTAR|TOPKDV|TOP\s*KDV", re.I)
ATLA = re.compile(r"KDV|K[O0D][VWY]\b|K[O0D][VWY]\s*%|^\W*K[O0D][VWY]|MATRAH|NAK[İI]T|KRED[İI]|KART|PARA\s*[ÜU]ST|ECR|BANK|F[İI]Ş\s*NO|"
                  r"FAT\s*NO|ETTN|VKN|MERS[İI]S|TARİH|SAAT|Miktar|Fiyat|Yalnız|[İI]ND[İI]R", re.I)
TARIH = re.compile(r"\b(0[1-9]|[12]\d|3[01])[./-](0[1-9]|1[0-2])[./-](20\d{2})\b")   # sadece geçerli tarih
PARA_ISARET = [(r"USD|\$", "USD"), (r"EUR|€", "EUR"), (r"GBP|£", "GBP"), (r"IQD|DİNAR", "IQD")]

def para_bul(metin):
    """Para birimi: tutarın hemen yanındaki işaretlere oy ver. Varsayılan TL."""
    oy = {"TRY": len(re.findall(r"TL\b|₺|Türk Lira", metin, re.I))}
    for ad, kod in PARA_ISARET:
        oy[kod] = len(re.findall(rf"(?:{ad})\s*\d+[.,]\d{{2}}|\d+[.,]\d{{2}}\s*(?:{ad})", metin))
    kod = max(oy, key=oy.get)
    return kod if oy[kod] >= 2 or kod == "TRY" else "TRY"

def sayiya(s):
    return float(s.replace(".", "").replace(",", "."))

def duzelt(satir):
    # sayı içindeki I/l harflerini rakama çevir (ör. vI2,90 -> v12,90)
    satir = re.sub(r"(?<=\d)[Il|](?=\d)|(?<=[^\w])[Iil](?=\d)", "1", satir)
    satir = re.sub(r"(?<=[vVuUbLtyY(&£])[iIl](?=\d)", "1", satir)        # vi35,00 -> v135,00
    satir = re.sub(r"(?<![\w,])[oO],(?=\d{2})", "0,", satir)          # vo,00 -> v0,00
    satir = re.sub(r"(?<![\d,])[)D\]]\s*[,.](\d{3})\s*K[G6]", r"0,\1KG", satir)   # ),708KG -> 0,708KG
    satir = re.sub(r"(?<=\d),\s(?=\d{2}\b)", ",", satir)                 # 156, 07 -> 156,07
    return re.sub(r"(?<=\d)K6\b", "KG", satir)                        # K6 -> KG

BUYUK = "A-ZÇĞİÖŞÜ"
# 1 8683262445097 BASKENT ... (sıra no bazen yanlış okunur, barkod 2+ hane)
BASLIK = re.compile(r"^\W*(?:\S{1,3}\s+){0,2}\d{2,14}\s+(?!ADET|KG|AD\b|GR|LT)([A-ZÇĞİÖŞÜ].*)$")

# Metro tipi: 2926282017360 0208515 *MUZ ANAMUR ... (barkod sonrası ilk büyük harfli kelimeden)
BARKODLU = re.compile(rf"\d[\d)(]{{3,}}.*?[*«#»\s]([{BUYUK}]{{3,}}(?:\s.*)?)$")

def kelimeler(t):
    """Sadece büyük harf/rakam kelimeleri al, kenardaki çöpleri at."""
    t = MIKTAR.sub(" ", t)
    kel = [w.strip("|©<>—-_*,.;:'\"“”") for w in t.split()]
    kel = [w for w in kel if w and re.fullmatch(rf"[({BUYUK}0-9][{BUYUK}0-9.,\-()/%]*", w)
           and not re.fullmatch(r"\d{6,}", w)]
    while kel and (kel[-1].isdigit() or (len(kel[-1]) <= 2 and not re.fullmatch(r"\d+[A-Z]+", kel[-1]))):
        kel.pop()   # sondaki çöp
    while kel and len(kel[0]) <= 1: kel.pop(0)                         # baştaki çöp
    return kel

def ayristir(metin):
    r = {"urunler": [], "toplam": None, "kdv": None, "tarih": None, "para": "TRY"}
    r["para"] = para_bul(metin)
    toplamlar = []
    ad = []                                             # fiyatı alt satırda olan ürün adı
    for satir in map(duzelt, metin.splitlines()):
        satir = satir.strip()
        if not satir: continue
        for t in TARIH.finditer(satir): r.setdefault("tarihler", []).append(".".join(t.groups()))
        if not r["tarih"] and (t := TARIH.search(satir)): r["tarih"] = ".".join(t.groups())
        tutarlar = TUTAR.findall(satir)
        if KDV.search(satir) and tutarlar:
            r["kdv"] = sayiya(tutarlar[-1]); ad = []; continue
        if TOPLAM.search(satir) and tutarlar:
            toplamlar.append(sayiya(tutarlar[-1])); ad = []; continue
        if ATLA.search(satir):
            if tutarlar: ad = []
            continue
        miktar = MIKTAR.search(satir)
        b = BASLIK.match(satir) or (not tutarlar and BARKODLU.search(satir))
        if b:                                           # yeni ürün başlığı
            ad = kelimeler(b.group(1))
            if not tutarlar: continue
        elif ad and tutarlar:                           # başlığın altındaki fiyat satırı
            pass
        elif not tutarlar or (not miktar and len(tutarlar) < 2 and not kelimeler(satir[:satir.find(tutarlar[0])])):
            if ad and (k := kelimeler(satir)): ad += k  # ad devamı (ör. YAGLI)
            continue
        on = kelimeler(satir[:satir.find(tutarlar[0])])
        isim = " ".join(ad) if ad else " ".join(on)
        ad = []
        if len(isim) < 2: continue
        if not re.search(rf"[{BUYUK}]{{3}}", isim) or re.fullmatch(r"(ADET|AD|KG|GR|LT|PK|\W|\s)+", isim):
            isim = "(ad okunamadı)"
        if sayiya(tutarlar[-1]) == 0 and not miktar: continue
        fiyat = sayiya(tutarlar[-1])
        if miktar and fiyat == 0:   # satır tutarı okunamadı: miktar x birim fiyat
            fiyat = round(sayiya(miktar.group(1) + (",0" if "," not in miktar.group(1) else "")) * sayiya(tutarlar[0]), 2)
        tutarli = False
        if len(tutarlar) >= 2: fiyat = kesik_onar(fiyat, tutarlar)
        if miktar and len(tutarlar) >= 2:
            fiyat = miktar_kontrol(miktar.group(1), sayiya(tutarlar[0]), fiyat)
            tutarli = miktar_tutarli(miktar.group(1), sayiya(tutarlar[0]), fiyat)
        r["urunler"].append({"ad": isim, "miktar": miktar.group(0) if miktar else "", "tutarli": tutarli,
                             "fiyat": fiyat, "para": r["para"]})
    r["toplamlar"] = toplamlar
    genel_onar(r, metin)
    if toplamlar:   # TUTAR, GENEL TOPLAM... birden çok satır: en çok tekrarlananı al
        r["toplam"] = max(toplamlar, key=lambda x: (toplamlar.count(x), toplamlar.index(x)))
    return onar(r)

def lira_haric(x):
    """₺ işareti çoğu zaman 4/6/8/0 okunur: 4852,35 -> 852,35"""
    t = f"{x:.2f}"
    return float(t[1:]) if len(t) >= 6 and t[0] in "4680" else None

KDV_ORANLARI = (1.0, 1.01, 1.10, 1.20)        # Metro gibi fişlerde satır tutarı KDV dahil

def miktar_tutarli(miktar, birim, fiyat):
    try: q = float(miktar.replace(",", "."))
    except ValueError: return False
    return any(abs(fiyat - q * birim * k) <= max(0.05, q * birim * 0.005) for k in KDV_ORANLARI)

def miktar_kontrol(miktar, birim, fiyat):
    """Satır tutarı ≈ miktar × birim fiyat (× KDV) olmalı. Tutmazsa ₺→4 ya da kesik okuma onar."""
    try: q = float(miktar.replace(",", "."))
    except ValueError: return fiyat
    for b in filter(None, [birim, lira_haric(birim)]):
        for k in KDV_ORANLARI:
            beklenen = round(q * b * k, 2)
            tol = max(0.05, beklenen * 0.005)
            if abs(fiyat - beklenen) <= tol: return fiyat
            lh = lira_haric(fiyat)
            if lh is not None and abs(lh - beklenen) <= tol: return lh
            # kesik okuma: 6,33 -> 566,33 (son haneler aynı, en az 3 hane)
            fs, bs = f"{fiyat:.2f}", f"{beklenen:.2f}"
            for d in (-0.01, 0, 0.01):                 # kuruş yuvarlaması
                bs = f"{beklenen + d:.2f}"
                if len(fs) >= 4 and len(bs) > len(fs) and bs.endswith(fs): return float(bs)
    return fiyat

def kesik_onar(fiyat, tutarlar):
    """Fiyat kesik okunduysa (566,33 -> 6,33): satırdaki diğer tutar × KDV'nin son haneleri mi?"""
    fs = f"{fiyat:.2f}"
    digerleri = [sayiya(t) for t in tutarlar[:-1]]
    if not digerleri or fiyat >= max(digerleri) / 5: return fiyat     # makul, dokunma
    for d in digerleri:
        for k in KDV_ORANLARI:
            for e in (-0.01, 0, 0.01):
                bs = f"{round(d * k, 2) + e:.2f}"
                if len(bs) > len(fs) and bs.endswith(fs): return float(bs)
    return fiyat

def genel_onar(r, metin):
    """Kesik fiyat (6,33): fişte en az 2 kez geçen bir tutarın (566,33) son haneleriyse onu kullan."""
    tum = [sayiya(t) for t in TUTAR.findall("\n".join(map(duzelt, metin.splitlines())))]
    if not tum: return
    tavan = max(tum)
    for u in r["urunler"]:
        fs = f"{u['fiyat']:.2f}"
        if len(fs) > 5: continue                          # sadece kısa (≤ 9,99..99,99) fiyatlar
        aday = [t for t in set(tum) if tum.count(t) >= 2 and len(f"{t:.2f}") > len(fs)
                and f"{t:.2f}".endswith(fs)]
        if not aday: continue
        yeni = max(aday, key=tum.count)
        if sum(v["fiyat"] for v in r["urunler"]) - u["fiyat"] + yeni <= tavan + 0.05:
            u["fiyat"] = yeni

def adaylar(x):
    return [x] + ([lira_haric(x)] if lira_haric(x) is not None else [])

def onar(r):
    """Ürün toplamı fiş toplamını tutmuyorsa: ₺→4 hatasını ya da çöp satırı (KDV tablosu vb.) düzelt."""
    us = r["urunler"]
    toplam_aday = []
    for t in r.get("toplamlar", []):
        for a in adaylar(t):
            if a not in toplam_aday: toplam_aday.append(a)
    toplam_aday.sort(key=lambda a: -sum(abs(a - b) < .005 or abs(a - (lira_haric(b) or -1)) < .005
                                        for b in r.get("toplamlar", [])))
    def dene(T):
        S = sum(u["fiyat"] for u in us)
        if abs(S - T) < .05: return us
        # tek değişiklik: bir satırı sil ya da baştaki 4'ü at
        degisik = []
        for i, u in enumerate(us):
            degisik.append((i, None))
            if lira_haric(u["fiyat"]) is not None: degisik.append((i, lira_haric(u["fiyat"])))
        for i, yeni in degisik:
            if abs(S - us[i]["fiyat"] + (yeni or 0) - T) < .05:
                return [dict(u, fiyat=yeni) if j == i and yeni is not None else u
                        for j, u in enumerate(us) if not (j == i and yeni is None)]
        for (i, y1), (j, y2) in itertools.combinations(degisik, 2):   # iki değişiklik
            if i == j: continue
            if abs(S - us[i]["fiyat"] + (y1 or 0) - us[j]["fiyat"] + (y2 or 0) - T) < .05:
                sonuc = []
                for k, u in enumerate(us):
                    yeni = y1 if k == i else y2 if k == j else u["fiyat"]
                    if (k in (i, j)) and yeni is None: continue
                    sonuc.append(dict(u, fiyat=yeni))
                return sonuc
        return None
    for T in toplam_aday:
        if T <= 0: continue
        yeni = dene(T)
        if yeni is not None:
            r["urunler"], r["toplam"] = yeni, T
            break
    if r["kdv"] and r["toplam"] and r["kdv"] > r["toplam"] * 0.17 and lira_haric(r["kdv"]):
        r["kdv"] = lira_haric(r["kdv"])
    return r

def puan(r):
    """Ürünlerin toplamı fişin toplamını tutuyorsa en iyi sonuç budur."""
    top = sum(u["fiyat"] for u in r["urunler"])
    tutuyor = r["toplam"] is not None and abs(top - r["toplam"]) < 0.05
    dolu = sum(u["fiyat"] > 0 for u in r["urunler"]) + sum(u.get("tutarli", False) for u in r["urunler"])
    adli = sum(u["ad"] != "(ad okunamadı)" for u in r["urunler"])
    return (tutuyor, dolu * 10 + adli)

# (kırpma payı, psm, genişlik, açı): toplam tutana kadar sırayla
DENEMELER = [(3, 4, 1500, 0), (6, 4, 1500, 0), (3, 6, 1500, 0),
             (3, 4, 2200, 0), (3, 4, 1500, 2), (3, 4, 1500, -2)]

def oyla(en_iyi, sonuclar):
    """Toplam okunamadıysa: her ürünün fiyatını denemeler arasında oyla."""
    def kel(ad): return {w for w in ad.split() if len(w) >= 3 and "okunamad" not in w}
    def ayni(a, b):                                   # en az 2 ortak kelime (tek kelimeyse 1)
        k1, k2 = kel(a), kel(b)
        return len(k1 & k2) >= min(2, len(k1), len(k2)) > 0
    for u in en_iyi["urunler"]:
        fiyatlar = [v["fiyat"] for r in sonuclar for v in r["urunler"]
                    if ayni(v["ad"], u["ad"]) and v["fiyat"] > 0]
        if fiyatlar:
            kendi = u["fiyat"]                        # eşitlikte en iyi denemenin okuduğu kalır
            u["fiyat"] = max(set(fiyatlar), key=lambda f: (fiyatlar.count(f), f == kendi))
    return en_iyi

def tara(yol, ayrinti=False):
    gri = cv2.cvtColor(cv2.imread(yol), cv2.COLOR_BGR2GRAY)
    en_iyi, sonuclar = None, []
    for pay, psm, gen, aci in DENEMELER:
        resim, kutu = hazirla(gri, pay, gen, aci)
        cv2.imwrite("/tmp/hazir.png", resim)
        metin = subprocess.run(["tesseract", "/tmp/hazir.png", "-", "-l", "tur", "--psm", str(psm)],
                               capture_output=True, text=True).stdout
        r = ayristir(metin)
        sonuclar.append(r)
        if ayrinti: print("deneme", pay, psm, gen, aci, puan(r), [(u["ad"][:12], u["fiyat"]) for u in r["urunler"]])
        if en_iyi is None or puan(r) > puan(en_iyi): en_iyi = r
        if puan(r)[0]: break                    # toplam tuttu, dur
    if not puan(en_iyi)[0]:      # toplam tutmadı: eşit puanda diğer denemelerle en çok uyuşanı seç
        def ortak(r):
            return sum(any(abs(v["fiyat"] - u["fiyat"]) < .005 for v in o["urunler"])
                       for u in r["urunler"] for o in sonuclar if o is not r)
        en_iyi = max(sonuclar, key=lambda r: (puan(r), ortak(r)))
    tarihler = [t for r in sonuclar for t in r.get("tarihler", [])]
    if tarihler: en_iyi["tarih"] = max(set(tarihler), key=tarihler.count)   # tarih oylaması
    return en_iyi if puan(en_iyi)[0] else oyla(en_iyi, sonuclar)

if __name__ == "__main__":
    r = tara(sys.argv[1], "-v" in sys.argv)
    for u in r["urunler"]:
        print(f"{u['ad']:<36} {u['miktar']:<9} {u['fiyat']:>9.2f} {u['para']}")
    print("Ürün toplamı:", round(sum(u["fiyat"] for u in r["urunler"]), 2),
          "| TOPLAM:", r["toplam"], "| KDV:", r["kdv"], "| Tarih:", r["tarih"])
