# EDAYAZ TV — TV Gereksinimleri ve Kabul Kontrol Listesi

Bu belge, 31.12.2026 tarihli kullanıcı gereksinim görüşmesinde verilen kararların izlenebilir kaydıdır. **Belgede yazılı olması, özelliğin uygulamada tamamlandığı anlamına gelmez.** Her madde kod, test ve cihaz doğrulaması tamamlandığında [x] yapılmalıdır.

## Doğrulama durumları
- [ ] Bekliyor / henüz doğrulanmadı
- [x] Yalnızca kod ve test kanıtı bulunduğunda tamamlandı olarak işaretlenir.

## TV ana yapısı ve kanal listeleri
- [ ] TV altında Türkiye Kanalları ve Dünya Kanalları ayrı bölümler.
- [ ] Dünya kanalları ülke listeleri ve tüm ülkelerin birleşik ortak havuzu.
- [ ] Ortak dünya havuzunda varsayılan tüm ülkelerin tüm kanalları; kategori seçilince tüm dünyadan o kategori.
- [ ] Ülke listesinde Tümü seçeneği; ülke değişiminde kategori filtresi sıfırlanır.
- [ ] Arama metni ülke değişiminde korunur.
- [ ] Ortak dünya listesinde ülke adına göre ayrı arama yok; kategori filtresi yeterli.
- [ ] Ortak listede her kanal logosunun yanında ülke bayrağı.
- [ ] Aynı kanalın farklı yayın URL'leri ayrı kayıt olarak tutulur.
- [ ] Aynı URL ikinci kez eklenmez; farklı URL'ler korunur.
- [ ] Türkiye ve seçilmiş dünya ülke listeleri kullanıcı onayı olmadan güncellenmez; yalnızca istenen ülke taranır.
- [ ] Kanal adı/dil/kategori gibi gereksiz satır etiketleriyle liste kalabalıklaştırılmaz; kategori filtrede yer alır.

## Kanal oynatıcı ve görünüm
- [ ] TV'ye girildiğinde son izlenen kanal otomatik açılır; liste görünür kalır.
- [ ] Kanal seçimi anında oynatır; liste ekranda kalır.
- [ ] Kanal logoları M3U logosundan, yoksa kanal adı+ülkeye göre aranarak alınır; logo önbelleği tutulur.
- [ ] Logo bulunamazsa genel tek tip ikon yerine kanal baş harfi/adı, ülke bayrağı ve kategori işaretinden kanala özel fallback üretilir.
- [ ] Kanal kalitesi yalnızca doğrulanmışsa SD/HD/Full HD/4K gösterilir.
- [ ] Ses/parlaklık hareketi sırasında sayısal değer gösterilir; hareket bitince kaybolur.
- [ ] Ekran kilidi: yayın sürer, dokunmatik kontroller kilitlenir; belirlenen noktaya uzun basınca açılır.
- [ ] Geri tuşunda ek çıkış onayı gösterilmez.
- [ ] Ayrı tekrar dene düğmesi yok; otomatik bağlantı kurtarma korunur.
- [ ] Kanal listesi genişliği sabit; saat/tarih gösterimi yok.
- [ ] Telefonun yerel ses çıkışı seçimi kullanılır; uygulamada ikinci bir ses çıkışı menüsü yok.
- [ ] Ekran görüntüsü için uygulama düğmesi yok.
- [ ] PiP eklenmeyecek.
- [ ] Chromecast/uyumlu Android TV'ye aktarım; telefon kumanda olarak kanal/ses/durdur kontrolü yapar; aktarım sırasında telefon ekranı kapansa da TV yayını devam eder.
- [ ] Kanal listesinde ülke bayrağı ve kanal logosu birlikte gösterilir.
- [ ] Yayın dili/kategori satır etiketi gösterilmez; kategori filtre olarak sunulur.
- [ ] Favori dışında ikinci işaretleme yok; alfabetik sıralama yok.
- [ ] Arama kutusunda temizleme X düğmesi; eşleşme vurgusu yok.
- [ ] Kanal listesini başa döndüren hızlı düğme.
- [ ] Kanal listesi kaydırma konumu ülke bazında ayrı hatırlanır.

## Ölçek, yön ve dokunmatik hareketler
- [ ] Yatay görünüm tam ekran.
- [ ] Dikey tam ekran düğmesi görüntüyü ortalar; yönü zorla yataya çevirmez.
- [ ] Ölçek seçenekleri: doldur, esnet, sığdır, orijinal oran, 16:9, 4:3.
- [ ] İki parmak çapraz yakınlaştırma oranı korur; yatay hareket yalnız genişliği, dikey hareket yalnız yüksekliği değiştirir; yakınlaştırılmış görüntü taşınabilir.
- [ ] İlk dokunuş kontrolleri gösterir, ikinci dokunuş gizler; otomatik kaybolma yok.
- [ ] Sağ kenar dikey hareket ses, sol kenar dikey hareket parlaklık.
- [ ] Daire hareketi çoklu ekranı açar.
- [ ] Çift dokunma yatay kayan kanal listesini açar.
- [ ] Üçlü dokunma çoklu ekran kategori seçimini açar.
- [ ] Orta bölgedeki mevcut kanal/list gezinme hareketi korunur.
- [ ] Mikrofon düğmesi dikey ve yatay ekranda üstte, kolay erişilir.
- [ ] Hareket kılavuzu gerçek hareket eşlemeleriyle tutarlı.

## Çoklu ekran
- [ ] Dikey 2 sütun × 5 satır; yatay 5 sütun × 2 satır; toplam 10 kanal.
- [ ] Kanallar mevcut liste sırasına göre 10'arlı sayfalara bölünür; yatay kaydırma ve sayfa X/Y göstergesi.
- [ ] Bir kanala ilk dokunuş yalnız o kanalın sesini açar; diğerleri sessiz.
- [ ] Seçili aynı kanala ikinci dokunuş tek kanal tam ekrana döner.
- [ ] Aynı anda tek kanalın sesi duyulur.

## Kanal düzenleme ve listeler
- [ ] Bağımsız kanal düzenleme ekranı; kanal sesli/metin seçilir, hedef sıra sesli/metin girilir.
- [ ] Birden çok düzenleme biriktirilir ve tek Kaydet ile uygulanır.
- [ ] Uzun basıp sürükle-bırak ile sıralama; kalıcı kaydetme.
- [ ] Ana listede sıra numarası gösterilmez; yalnız düzenleme alanında kullanılır.
- [ ] Favori kalbi; ayrı favoriler listesi.
- [ ] Türkiye/Dünya listeleri ayrı; ortak arama/filtre mantığı ve birleştirilebilir ülke+kategori+dil filtreleri.
- [ ] Metin ve sesli arama aynı arama algoritmasını kullanır.
- [ ] Son izlenen liste/kanal bağlamı korunur; ayrı son izlenenler listesi oluşturulmaz.
- [ ] Kanal değişiminde bilgi bindirmesi yok.

## Yayın hata yönetimi ve toplu kontrol
- [ ] Yayın hatasında önce Wi-Fi/mobil veri/internet durumu teşhis edilir; genel ağ sorunu kanal bozuk diye işaretlenmez.
- [ ] Wi-Fi kapalı, mobil veri kapalı, internet yok, internet var ama akış yok durumları ayrı bildirilir.
- [ ] Bağlantı geri gelince son kanal otomatik sürdürülür.
- [ ] Bir kanalın alternatif URL'leri otomatik denenir; çalışan URL sonraki açılış için hatırlanır.
- [ ] Başarısız kanal ana listeden silinmez; ayrı Çalışmayan Kanallar bölümünde toplanır.
- [ ] Manuel toplu kontrol: tüm liste; varsayılan otomatik tarama yok.
- [ ] Kontrol renkleri: yeşil çalışıyor, kırmızı çalışmıyor, sarı kontrol edilmedi.
- [ ] Kontrol durdurulup kaldığı yerden sürdürülebilir.
- [ ] Rapor tarih/saat, kanal sayıları, hata nedenleri ve yalnız çalışmayan URL'leri içerir.
- [ ] Rapor CSV ve Excel olarak dışa aktarılabilir; M3U ve mevcut rapor dışa aktarımları korunur.
- [ ] Kontrol arka planda sürer; ekran kapalıyken de sürmesi hedeflenir.
- [ ] Yalnız Wi-Fi ile çalışır; Wi-Fi kesilince duraklar, geri gelince sürer; mobil veri kullanmaz.
- [ ] Başlamadan tahmini kanal sayısı ve yaklaşık süre gösterilir.
- [ ] Hız profilleri: Hızlı, Dengeli (varsayılan), Tasarruflu.
- [ ] Tamamlanınca bildirim; bildirime dokununca rapor açılır.
- [ ] Çalışmayan kanallar yeniden kontrol edilince düzelmiş olanlar ana listedeki eski konumlarına döner.
- [ ] Çalışmayan kanallar ekranında ülke/kategori filtresi yok.
- [ ] Ayrı “Tekrar Dene” düğmesi yok.

## Bağlantı, yaşam döngüsü ve performans
- [ ] Çoklu kalite varsa manuel kalite seçimi; tek kalite varsa doğrudan kullan.
- [ ] Ses ve altyazı kontrolleri yalnız akışta mevcutsa gösterilir.
- [ ] Akıllı ön yükleme/önbellek RAM ve pil kullanımını sınırlar.
- [ ] Uygulama arka plana geçince normal TV oynatımı duraklar; geri gelince aynı kanal sürer.
- [ ] Telefon ekranı kapanınca normal TV oynatımı tamamen durur; ekran açılınca son kanal sürdürülebilir.
- [ ] Yön değişiminde seçili kanal, liste, sayfa ve görüntü ayarları korunur.
- [ ] Harici ekrana aktarım aktifken telefon ekranı kapansa da harici yayın devam eder.

## Ayarlar, PIN, içe/dışa aktarma
- [ ] Ayrı TV Ayarları alanı: ölçek/yön/çoklu ekran/hareketler/liste-filtre/logo-kalite/ses-altyazı/bağlantı/önbellek/yedekleme-içe-dışa aktarma/güncelleme.
- [ ] Ayarlar otomatik kaydedilir; ayrıca manuel Kaydet düğmesi.
- [ ] Orijinal kanal listeleri değişmez; kişisel listeler ayrı saklanır; orijinale dön seçeneği.
- [ ] İçe aktarma mevcut listeye ekler; aynı URL yinelenmez; aynı isim farklı URL ise korunur; belirsiz olası kopyalar raporlanır.
- [ ] İçe aktarma raporu: eklenen/atlanan/olası kopyalar/toplam kanal/kaydetme durumu.
- [ ] QR ile cihazlar arası aktarım: kanal listesi, logo, favori, kişisel sıra, kategori, ülke ve tercihler.
- [ ] Otomatik genel yedekleme yok; güncelleme öncesi onaylı yedek ve kullanıcı isteğiyle tam dışa aktarma var.
- [ ] Varsayılan dışa aktarma M3U; JSON/CSV yalnız istenirse (toplu kontrol raporu CSV/Excel istisnası).
- [ ] Çevrimdışı kanal metadata/logo/favori/kategori/sıralama/arama çalışır; yayın için internet gerekir ve uyarı gösterilir.
- [ ] 4 haneli ebeveyn PIN'i; kilitli kanallar listeden, aramadan, kategoriden ve çoklu ekrandan tamamen gizlenir.
- [ ] PIN kurtarma güvenlik sorusu/yanıtı ile güvenli saklanır.
- [ ] Ekran kapatma için ayrı uyku zamanlayıcısı yok.
- [ ] Kullanıcı istemediği için uygulama içi koyu/açık tema seçimi eklenmez; mevcut tema korunur.
- [ ] Açılışta otomatik yedekleme yok; kullanıcı istediğinde tek tam yedek dosyası.
- [ ] Tam yedek başka telefona aktarılırken mevcut veriye eklenir; aynı URL tekrar eklenmez.
- [ ] Yedek dosya adı tarih-saat içerir; telefon paylaşım menüsüyle paylaşılır.

## Uygulama ve doğrulama ilkeleri
1. Her özellik için kod değişikliği, derleme sonucu ve mümkün olan otomatik testler kaydedilmelidir.
2. Android cihazda gerçek ağ/oynatıcı/izin/arka plan davranışı gerektirenler emülatör veya fiziksel cihaz testi olmadan “tam doğrulandı” sayılmaz.
3. Chromecast aktarımı, arka plan kontrolü, bildirim, ekran kapalı çalışma ve gerçek yayınların davranışı ayrıca cihaz testi gerektirir.
4. Derleme başarısı tek başına işlevsel doğrulama değildir.
5. Kullanıcıya yalnızca gerçekten kodlanmış ve test edilmiş özellikler tamamlandı diye bildirilir.

## Başlangıç denetimi — 31.12.2026
- [ ] Son görüşmede belirlenen tüm gereksinimler mevcut koda uygulanmış değil.
- [ ] Mevcut MainActivity içinde temel M3U okuma, tek oynatıcı, kısmi arama/favori/düzenleme, çoklu ekran ve temel ses/parlaklık hareketleri var.
- [ ] TV ülke bazlı ve tüm dünya birleşik kanal havuzu, güvenli ebeveyn PIN'i, toplu Wi-Fi kontrol servisi/raporu, tam yedek/QR aktarım, Cast desteği ve kapsamlı TV ayarları henüz doğrulanmadı.
- [ ] Mevcut GitHub Actions derlemesi 31.12.2026 tarihinde son commit için başarılı görünüyor; bu yalnızca mevcut kodun derlenebildiğini kanıtlar, son görüşme gereksinimlerini değil.
