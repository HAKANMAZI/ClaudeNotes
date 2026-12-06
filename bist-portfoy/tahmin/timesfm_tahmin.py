"""TimesFM 2.5 ile BIST hisseleri için haftalık / aylık / yıllık fiyat tahmini.

Kullanım:  python timesfm_tahmin.py [ÇIKTI_KLASÖRÜ]
Gerekenler: pip install "timesfm[torch]" numpy requests
Veri: Yahoo Finance günlük kapanış (bölünme/bedelsiz düzeltilmiş), son 5 yıl.
"""
import json, sys, os, datetime
import numpy as np, requests, timesfm

HISSELER = ["THYAO","TUPRS","KCHOL","DOAS","KOTON","PAPIL","KFEIN","BIMAS","ENKAI",
            "FROTO","MGROS","CCOLA","TCELL","TUREX","ARDYZ","FONET","TERA","ASELS"]
# Fiyat serisi tahmine uygun olmayanlar (tabloda not olarak gösterilir, testte kullanılmaz)
HARIC = {"TERA": "Eylül–Ekim 2026'da art arda tabanla ~%95 düştü, Kasım'dan beri işlem görmüyor (SPK soruşturması)."}
UFUKLAR = {"1 hafta": 5, "1 ay": 21, "1 yıl": 252}   # işlem günü
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.abspath(__file__))

def kapanislar(kod):
    url = f"https://query1.finance.yahoo.com/v8/finance/chart/{kod}.IS?range=5y&interval=1d"
    r = requests.get(url, headers={"User-Agent": "Mozilla/5.0"}, timeout=30).json()["chart"]["result"][0]
    c = np.array([x for x in r["indicators"]["quote"][0]["close"] if x is not None], dtype=float)
    return c

model = timesfm.TimesFM_2p5_200M_torch.from_pretrained("google/timesfm-2.5-200m-pytorch", torch_compile=False)
model.compile(timesfm.ForecastConfig(max_context=1024, max_horizon=256, normalize_inputs=True,
              use_continuous_quantile_head=True, force_flip_invariance=True,
              infer_is_positive=True, fix_quantile_crossing=True))

veri = {k: kapanislar(k) for k in HISSELER}

# --- Tahmin ---
H = max(UFUKLAR.values())
point, quant = model.forecast(horizon=H, inputs=[veri[k][-1024:] for k in HISSELER])
sonuc = []
for i, k in enumerate(HISSELER):
    son = veri[k][-1]
    satir = {"hisse": k, "son_fiyat": round(son, 2)}
    for ad, h in UFUKLAR.items():
        q = quant[i, h - 1]          # [ortalama, q10, q20, ..., q90]
        satir[ad] = {"medyan": round(float(q[5]), 2), "p10": round(float(q[1]), 2), "p90": round(float(q[9]), 2),
                     "degisim": round(float(q[5] / son - 1), 4)}
    sonuc.append(satir)

# --- Geriye dönük test: son 1 yılda 21 günlük tahminlerin yön isabeti ve hatası ---
test = {}
for ad, h in [("1 hafta", 5), ("1 ay", 21)]:
    dogru = toplam = 0; hatalar = []
    for k in HISSELER:
        if k in HARIC: continue
        c = veri[k]
        for kesim in range(len(c) - 252, len(c) - h, 21):
            if kesim < 300: continue
            _, qq = model.forecast(horizon=h, inputs=[c[max(0, kesim - 1024):kesim]])
            tahmin, gercek, onceki = qq[0, h - 1, 5], c[kesim + h - 1], c[kesim - 1]
            dogru += int(np.sign(tahmin - onceki) == np.sign(gercek - onceki)); toplam += 1
            hatalar.append(abs(tahmin / gercek - 1))
    test[ad] = {"yon_isabeti": round(dogru / toplam, 3), "ortalama_hata": round(float(np.mean(hatalar)), 4), "ornek": toplam}

tarih = datetime.date.today().isoformat()
json.dump({"tarih": tarih, "model": "google/timesfm-2.5-200m-pytorch", "tahminler": sonuc, "geriye_donuk_test": test},
          open(os.path.join(OUT, "tahmin.json"), "w"), ensure_ascii=False, indent=1)

pct = lambda x: f"{x*100:+.1f}%".replace(".", ",")
tl = lambda x: f"{x:,.2f}".replace(",", "X").replace(".", ",").replace("X", ".")
md = [f"# TimesFM tahmini ({tarih})", "",
      "Model: google/timesfm-2.5-200m-pytorch · Veri: Yahoo Finance günlük kapanış, son 4 yıl bağlam.",
      "Medyan = en olası değer; aralık = %10–%90 olasılık bandı.", "",
      "| Hisse | Son | 1 hafta | 1 ay | 1 yıl | 1 yıl aralığı |", "|---|---:|---:|---:|---:|---:|"]
for s in sorted([s for s in sonuc if s["hisse"] not in HARIC], key=lambda s: -s["1 yıl"]["degisim"]):
    y = s["1 yıl"]
    md.append(f"| {s['hisse']} | {tl(s['son_fiyat'])} | {pct(s['1 hafta']['degisim'])} | {pct(s['1 ay']['degisim'])} | "
              f"{pct(y['degisim'])} ({tl(y['medyan'])}) | {tl(y['p10'])} – {tl(y['p90'])} |")
for k, neden in HARIC.items():
    md.append(f"| {k} | {tl(veri[k][-1])} | — | — | — | {neden} |")
md += ["", "## Geriye dönük test (son 1 yıl)", "", "| Ufuk | Yön isabeti | Ortalama hata | Örnek |", "|---|---:|---:|---:|"]
for ad, t in test.items():
    md.append(f"| {ad} | %{t['yon_isabeti']*100:.0f} | %{t['ortalama_hata']*100:.1f} | {t['ornek']} |")
md += ["", "Yatırım tavsiyesi değildir. Model yalnızca geçmiş fiyat hareketine bakar; bilanço, haber ve makro verileri kullanmaz."]
open(os.path.join(OUT, "TAHMIN.md"), "w").write("\n".join(md) + "\n")
print("\n".join(md))
