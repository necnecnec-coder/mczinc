# MCZinc

Kırmızı ve Mavi takım sunucusu için hepsi tek pluginde. **Purpur 1.21.11**, Java 21.

Hazır jar: [`jar/MCZinc.jar`](jar/MCZinc.jar)

## Kurulum

1. `MCZinc.jar` dosyasını sunucunun `plugins` klasörüne at.
2. `server.properties` içinde `online-mode=false` yap (korsan hesaplar girebilsin).
3. Bedrock (telefon, konsol) oyuncuları için ayrıca **Geyser-Spigot**, **Floodgate** ve **ViaVersion** kur.
   ViaVersion gerekli, çünkü güncel Geyser 1.21.11'den yeni bir Java sürümüyle bağlanıyor.
   Geyser ayarında `auth-type: floodgate` olsun.
4. Sunucuyu aç, **hemen gir ve `/register` yap**, sonra konsola `op <nickin>` yaz.
   Korsan sunucuda nickini ilk kaydeden hesabın sahibi olur.

Essentials, LuckPerms gibi ek pluginlere gerek yok (`/warp`, `/spawn`, `/sell`, rütbeler içinde).

## İlk ayarlar (oyun içinden)

`/admin` yaz. Kitap simgesi (**Kurulum durumu**) neyin eksik olduğunu gösterir.

| Ne | Nerede |
|---|---|
| Lobi | `/admin` > Konumlar, olduğun yerde **Lobi** |
| Takım merkezleri | `/admin` > Takımlar, olduğun yerde sol tık |
| Haritayı ikiye bölme | `/admin` > Harita Sınırı, çizginin geçeceği yerde **X** veya **Z** |
| Düello alanı | `/admin` > Konumlar: **Düello 1** ve **Düello 2** |
| Düello izleme noktası | `/setwarp duello` |
| Kasalar | Bir bloğa bak: `/kasa koy 1` ... `/kasa koy 5` |
| Market, satış, yetenek blokları | `/kasa koy market`, `/kasa koy sat`, `/kasa koy yetenek` |
| Lider | `/kirmizitakimlider <oyuncu>`, `/mavitakimlider <oyuncu>` |
| Yeni dünya | `/admin` > Konumlar > Dünya oluştur (`maden normal`, `arena duz`) |

## Oyuncu komutları

| Komut | İşi |
|---|---|
| `/register <şifre> <şifre>`, `/login <şifre>`, `/sifredegistir` | Giriş |
| `/takim` | Takım menüsü (merkez, parlama aç/kapat) |
| `/lider` | Lider menüsü (bayrak, duyuru, merkez) |
| `/tc <mesaj>` | Takım sohbeti |
| `/us`, `/spawn`, `/warp <ad>` | Işınlanma |
| `/duello <oyuncu>`, `/duello kabul`, `/duello red` | Düello |
| `/shop`, `/sell`, `/sell el`, `/sell hepsi` | Market ve satış |
| `/para`, `/paragonder <oyuncu> <miktar>` | Para |
| `/yetenek` | Seviye ve yetenekler |

## Yönetici komutları

`/admin`, `/duyuru <üst yazı|alt yazı>`, `/kasa`, `/setwarp`, `/delwarp`.
Konsoldan kullanılabilenler için `/admin help`.

## Kasalar

Her anahtar oyuncu başına **bir kez** alınır (kasadan kasaya değiştirilebilir).
1-4. kasalar içindeki her şeyi verir, 5. kasa rastgele 3 eşya verir.
İçerik, fiyat ve alım hakkı: `/admin` > Kasalar.
Bir kasanın içindekiler anahtardan pahalıya satılabiliyorsa plugin uyarır.

## Bilinmesi gerekenler

- Takım parlaması **sadece Java** oyuncularında görünür, Bedrock bunu desteklemiyor.
- Bedrock oyuncuları Xbox hesabıyla doğrulandığı için şifre yazmadan girer (ayarlardan kapatılabilir).
- Ayar dosyaları `plugins/MCZinc/` klasöründe: `config.yml`, `messages.yml`, `crates.yml`,
  `ranks.yml`, `teams.yml`, `places.yml`, `prices.yml`, `players.yml`.
  Elle değiştirdiysen `/admin reload` yaz. `players.yml` dosyasını yedekle.
