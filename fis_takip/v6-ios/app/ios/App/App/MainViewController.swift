import UIKit
import Capacitor
import StoreKit

/// Ana ekran: yerel eklentileri (TNPro) Capacitor köprüsüne kaydeder.
class MainViewController: CAPBridgeViewController {
    override func capacitorDidLoad() {
        bridge?.registerPluginInstance(TNProPlugin())
    }
}

/// TRACKNOTE PRO — tek seferlik satın alma (App Store / StoreKit 2)
///
/// App Store Connect > Uygulama İçi Satın Alımlar'da kimliği "tracknote_pro" olan
/// "Tüketilmeyen" (Non-Consumable) bir ürün oluşturulmalı.
///
/// JavaScript: Capacitor.Plugins.TNPro.durum() / satinAl() / geriYukle()
/// Android eklentisiyle aynı alanları döndürür: play, pro, hazir, fiyat (+ bekliyor).
@objc(TNProPlugin)
public class TNProPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "TNProPlugin"
    public let jsName = "TNPro"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "durum", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "satinAl", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "geriYukle", returnType: CAPPluginReturnPromise)
    ]

    private static let urunKimligi = "tracknote_pro"
    private var urun: Product?
    private var pro = false
    private var hazir = false
    private var dinleyici: Task<Void, Never>?

    override public func load() {
        // Uygulama dışında (ör. Aile Paylaşımı, başka cihaz) gelen işlemleri yakala
        dinleyici = Task { [weak self] in
            for await sonuc in Transaction.updates {
                if case .verified(let islem) = sonuc, islem.productID == TNProPlugin.urunKimligi {
                    await islem.finish()
                    await self?.hakKontrol()
                }
            }
        }
        Task { [weak self] in await self?.hazirla() }
    }

    deinit { dinleyici?.cancel() }

    private func hazirla() async {
        do {
            let liste = try await Product.products(for: [TNProPlugin.urunKimligi])
            urun = liste.first
            hazir = urun != nil
        } catch { hazir = false }
        await hakKontrol()
    }

    /// Daha önce alınmış Pro var mı? (aynı Apple Kimliğinde cihaz değişse de geri gelir)
    private func hakKontrol() async {
        var var_ = false
        for await sonuc in Transaction.currentEntitlements {
            if case .verified(let islem) = sonuc,
               islem.productID == TNProPlugin.urunKimligi,
               islem.revocationDate == nil { var_ = true }
        }
        pro = var_
    }

    private func durumJs(bekliyor: Bool = false) -> JSObject {
        var o = JSObject()
        o["play"] = true   // iOS'ta ödeme mağaza üzerinden: Pro kilitli başlar
        o["pro"] = pro
        o["hazir"] = hazir
        o["fiyat"] = urun?.displayPrice ?? ""
        if bekliyor { o["bekliyor"] = true }
        return o
    }

    @objc func durum(_ call: CAPPluginCall) {
        Task {
            if urun == nil { await hazirla() } else { await hakKontrol() }
            call.resolve(durumJs())
        }
    }

    @objc func geriYukle(_ call: CAPPluginCall) {
        Task {
            try? await AppStore.sync()
            await hakKontrol()
            call.resolve(durumJs())
        }
    }

    @objc func satinAl(_ call: CAPPluginCall) {
        Task {
            if urun == nil { await hazirla() }
            guard let urun = urun else {
                call.reject("Ürün bulunamadı (App Store Connect'te tracknote_pro tanımlı mı?)")
                return
            }
            do {
                let sonuc = try await urun.purchase()
                switch sonuc {
                case .success(let dogrulama):
                    if case .verified(let islem) = dogrulama {
                        await islem.finish()
                        pro = true
                        call.resolve(durumJs())
                    } else {
                        call.reject("Satın alma doğrulanamadı")
                    }
                case .pending:
                    call.resolve(durumJs(bekliyor: true))
                case .userCancelled:
                    call.reject("iptal")
                @unknown default:
                    call.reject("Ödeme hatası")
                }
            } catch {
                call.reject("Ödeme hatası: \(error.localizedDescription)")
            }
        }
    }
}
