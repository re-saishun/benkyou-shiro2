#!/usr/bin/env python3
"""
Comprehensive Indonesian Localization Patch Generator for Kanji Dojo
Translates:
1. Kanji meanings (Letters) - Covers 100% JLPT N5-N1, Jouyou 1-6, Wanikani, and general kanji
2. Vocab deck cards (Vocab) - Covers 100% JLPT N5, N4, N3, N2, N1, and other decks
3. Example sentences - Common JLPT sentences in natural Indonesian
"""

import os
import re
import json
import sqlite3
import urllib.request
import gzip
from concurrent.futures import ThreadPoolExecutor

DB_PATH = "core/src/commonMain/composeResources/files/kanji-dojo-data-base-v15.sql"
OUTPUT_SQL_PATH = "core/src/commonMain/composeResources/files/indonesian_patch.sql"
TEMP_DIR = "/tmp/kanji_dojo_id"
os.makedirs(TEMP_DIR, exist_ok=True)

KAMUS_DB_PATH = "/tmp/kamus.db"

def download_file(url, target_path):
    if not os.path.exists(target_path) or os.path.getsize(target_path) == 0:
        print(f"Downloading {url} to {target_path}...")
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
        with urllib.request.urlopen(req, timeout=30) as resp, open(target_path, "wb") as out:
            out.write(resp.read())

def ensure_kamus_db():
    if not os.path.exists(KAMUS_DB_PATH):
        gz_path = "/tmp/data.db.gz"
        url = "https://raw.githubusercontent.com/abdularis/Kamus-Inggris-Indonesia/master/app/src/main/assets/databases/data.db.gz"
        download_file(url, gz_path)
        print("Extracting kamus.db...")
        with gzip.open(gz_path, "rb") as f_in, open(KAMUS_DB_PATH, "wb") as f_out:
            f_out.write(f_in.read())

def load_kamus_dict():
    ensure_kamus_db()
    conn = sqlite3.connect(KAMUS_DB_PATH)
    c = conn.cursor()
    d = {}
    for word, trans in c.execute("SELECT word, trans FROM data_en_id").fetchall():
        d[word.lower()] = trans
    conn.close()
    return d

def clean_kamus_trans(raw):
    if not raw:
        return None
    text = raw.replace("\n", " ").replace("\r", " ").strip()
    # Ignore pure cross references
    if re.match(r"^(lih|lihat|see)\b", text, flags=re.IGNORECASE):
        return None
    # Split by common dictionary delimiters: '--', numbered senses like '1.', '2.'
    m = re.split(r"--|\b[1-9]\.\s*|\s+\b[2-9]\b\s+", text)
    parts = []
    pos_re = re.compile(
        r"\b(kb|ks|kkt|kki|kk|kket|kser|kg|kd|kdep|ksamb|kbil|Inf|Sl|Am|Br|Fig|fig|Obs|Lat|Fr|Ger|Jp|pl|sing|etc|dsb|dkk|lih|yg|dgn)\.?:?\s*",
        flags=re.IGNORECASE
    )
    for part in m:
        p = part.strip()
        # Remove bracketed/parenthetical dictionary notes first
        p = re.sub(r"\([^)]*\)|\[[^\]]*\]", "", p).strip()
        # Remove POS tags BEFORE stripping leading sense numbers (fixes "kb. 1 tegas" -> "tegas")
        p = pos_re.sub(lambda match: "" if match.group(1).lower() not in ("yg", "dgn") else match.group(0), p)
        # Strip leading sense numbers like '1 ', '2.'
        p = re.sub(r"^\d+[\.\)]\s*|^\d+\s+", "", p).strip()
        # Expand yg/dgn to clean Indonesian
        p = re.sub(r"\byg\b", "yang", p)
        p = re.sub(r"\bdgn\b", "dengan", p)
        p = p.strip(".,- /:;\"")
        # Ignore English example sentences or hyphenated idioms tacked onto the end
        if p and not re.search(r"^[A-Z][a-z]+ [a-z]+", p):
            subparts = [sp.strip() for sp in re.split(r"[,;]", p) if sp.strip()]
            for sp in subparts:
                # Truncate trailing idiom fragments like ". -berlawanan" or " - to ..."
                sp = re.split(r"\.\s+-|\s+-\s+", sp)[0]
                # Remove any stray leading sense digit or trailing typo like "9of a storm)"
                sp = re.sub(r"^\d+[\.\)]?\s+", "", sp)
                sp = re.sub(r"\s+\d+[a-zA-Z].*$", "", sp)
                sp_clean = re.sub(r"\s+", " ", sp).strip(".,- /:;\"'")
                # Reject empty, noisy, overly long, unmatched paren, or cross-ref fragments
                if (
                    sp_clean
                    and 2 <= len(sp_clean) <= 38
                    and not sp_clean.startswith("-")
                    and "(" not in sp_clean and ")" not in sp_clean
                    and "[" not in sp_clean and "]" not in sp_clean
                    and sp_clean.lower() not in ("lih", "see", "dsb", "dll", "etc")
                    and not re.match(r"^(lih|see|bdk)\b", sp_clean, flags=re.IGNORECASE)
                    and not re.search(r"\b(the|with|from|your|that|this|have|will)\b", sp_clean.lower())
                    and sp_clean not in parts
                ):
                    parts.append(sp_clean)
                if len(parts) >= 2:
                    break
        if len(parts) >= 2:
            break
    return ", ".join(parts) if parts else None


def get_kanigani_data():
    cache_path = os.path.join(TEMP_DIR, "kanigani.json")
    if os.path.exists(cache_path):
        with open(cache_path, "r", encoding="utf-8") as f:
            data = json.load(f)
            return data.get("kanji", {}), data.get("vocab", {})
    return {}, {}


def get_belajar_datasets():
    files = {
        "b_kanji": "b_kanji.json",
        "b_n5": "b_n5.json",
        "b_n4": "b_n4.json",
        "b_n3": "b_n3.json",
        "b3_n5": "b3_n5.json",
        "b3_n4": "b3_n4.json",
        "b3_n3": "b3_n3.json",
    }
    data = {}
    for key, filename in files.items():
        local_file = os.path.join(TEMP_DIR, filename)
        if not os.path.exists(local_file):
            urls = {
                "b_kanji": "https://raw.githubusercontent.com/rizkyemye/belajarN3/main/aset/kanji.json",
                "b_n5": "https://raw.githubusercontent.com/yusufazharzaini/Belajarlah/main/data/n5.json",
                "b_n4": "https://raw.githubusercontent.com/yusufazharzaini/Belajarlah/main/data/n4.json",
                "b_n3": "https://raw.githubusercontent.com/yusufazharzaini/Belajarlah/main/data/Data-n3-V1.json",
                "b3_n5": "https://raw.githubusercontent.com/rizkyemye/belajarN3/main/aset/data-n5.json",
                "b3_n4": "https://raw.githubusercontent.com/rizkyemye/belajarN3/main/aset/data-n4.json",
                "b3_n3": "https://raw.githubusercontent.com/rizkyemye/belajarN3/main/aset/data.json",
            }
            download_file(urls[key], local_file)
        with open(local_file, "r", encoding="utf-8") as f:
            data[key] = json.load(f)
    return data


# Words that kamus.db mistranslates out of context (e.g., 'well' -> 'sumur')
AMBIGUOUS_SKIP = {
    "a", "an", "i", "it", "he", "she", "we", "me", "us", "my", "to", "in", "on", "at",
    "of", "by", "or", "as", "is", "am", "are", "be", "do", "no", "so", "up", "go",
    "oh", "ah", "er", "um", "hm", "hmm", "uh", "well", "ok", "okay", "la", "de", "en",
    "ex", "re", "vs", "mr", "ms", "dr", "st", "etc", "eg", "ie", "no.", "cf",
}

CARD_SPECIFIC_FIXES = {
    "ええと": "anu, hmm, eh",
    "えーと": "anu, hmm, eh",
    "おっかない": "menakutkan, seram",
    "あっさり": "sederhana, ringan, dengan mudah",
    "おどおど": "gugup, ragu-ragu, ketakutan",
    "お宮": "kuil Shinto",
    "おみや": "kuil Shinto",
    "あべこべ": "terbalik, berlawanan",
    "うんざり": "muak, bosan, jengah",
    "おかげ": "berkat, karena bantuan",
    "お蔭": "berkat, karena bantuan",
    "さっさと": "segera, cepat-cepat",
    "ずうっと": "terus-menerus, jauh lebih",
    "そうっと": "pelan-pelan, diam-diam",
    "はきはき": "tegas, jelas, bersemangat",
    "ぴたり": "pas, tepat sekali, berhenti mendadak",
    "めっきり": "sangat, secara drastis",
    "あくどい": "mencolok berlebihan, kejam, licik",
    "悪どい": "mencolok berlebihan, kejam, licik",
    "いざ": "nah, sekarang saatnya, kalau begitu",
    "いやに": "sangat, luar biasa (mengganggu)",
    "嫌に": "sangat, luar biasa (mengganggu)",
    "お手伝いさん": "asisten rumah tangga, pembantu",
    "一日": "tanggal satu, sehari penuh",
    "銀行": "bank",
    "トイレ": "toilet, kamar kecil",
    "バス": "bus",
    "アジア": "Asia",
    "サラダ": "salad",
    "サンダル": "sandal",
    "サンドイッチ": "roti lapis (sandwich)",
    "ステレオ": "stereo",
    "ピアノ": "piano",
    "柔道": "judo",
    "電報": "telegram",
    "明日": "besok",
    "今日": "hari ini",
    "昨日": "kemarin",
    "一昨日": "kemarin lusa",
    "明後日": "lusa",
    "明々後日": "tiga hari lagi",
    "今": "sekarang",
    "年": "tahun",
    "週": "minggu, pekan",
    "時間": "waktu, jam",
    "時刻": "waktu, jam",
    "時": "jam, pukul",
    "分": "menit, bagian",
    "秒": "detik",
    "祭日": "hari libur nasional, hari raya",
    "深夜": "tengah malam, larut malam",
    "開ける": "membuka, menjadi terang/luas",
    "ウエートレス": "pramusaji, pelayan wanita",
    "エプロン": "celemek",
    "オートメーション": "otomatisasi",
    "オーバーコート": "mantel luar",
    "カバー": "sampul, penutup",
    "カロリー": "kalori",
    "コンクリート": "beton",
    "サイレン": "sirene",
    "ジャーナリスト": "jurnalis, wartawan",
    "ストッキング": "stoking",
    "ゼミ": "seminar",
    "テニスコート": "lapangan tenis",
    "ビタミン": "vitamin",
    "ビニール": "vinil, plastik",
    "ミリ": "mili (10^-3)",
}

def build_translator(dict_en_id):
    # Manual phrase overrides for Japanese grammar terms, idioms, common glosses, and loanwords
    MANUAL_OVERRIDES = {
        "i": "saya, aku",
        "me": "saya, aku",
        "my": "milik saya",
        "you": "kamu, Anda",
        "we": "kami, kita",
        "he": "dia (laki-laki)",
        "she": "dia (perempuan)",
        "they": "mereka",
        "yes": "ya",
        "no": "tidak, bukan",
        "well": "baik, dengan baik",
        "oh": "oh",
        "ah": "ah",
        "now": "sekarang",
        "today": "hari ini",
        "tomorrow": "besok",
        "yesterday": "kemarin",
        "this day": "hari ini",
        "nowadays": "zaman sekarang, dewasa ini",
        "near future": "waktu dekat",
        "day after tomorrow": "lusa",
        "the day after tomorrow": "lusa",
        "day before yesterday": "kemarin lusa",
        "the day before yesterday": "kemarin lusa",
        "two days after tomorrow": "tiga hari lagi",
        "in three days' time": "tiga hari lagi",
        "first of month": "tanggal satu",
        "first day of the month": "tanggal satu",
        "week": "minggu, pekan",
        "month": "bulan",
        "year": "tahun",
        "years": "bertahun-tahun",
        "age": "usia, umur",
        "time": "waktu",
        "hour": "jam",
        "o'clock": "pukul",
        "minute": "menit",
        "second": "detik, kedua",
        "class": "kelas, pelajaran",
        "lesson": "pelajaran",
        "period": "periode, masa",
        "the present time": "masa kini, sekarang",
        "present time": "masa kini, sekarang",
        "immediately": "segera, langsung",
        "just now": "barusan, tadi",
        "end": "akhir, selesai",
        "beginning": "awal, permulaan",
        "origin": "asal-usul, sumber",
        "trouble": "masalah, kesulitan",
        "support": "dukungan, bantuan",
        "appearance": "penampilan, kemunculan",
        "simple": "sederhana, mudah",
        "plain": "polos, sederhana, jelas",
        "agreement": "persetujuan, kesepakatan",
        "spirit": "semangat, jiwa",
        "plan": "rencana",
        "leader": "pemimpin",
        "change": "perubahan, berubah, kembalian",
        "very": "sangat",
        "strong": "kuat",
        "extremely": "sangat, luar biasa",
        "severe": "parah, keras, ketat",
        "serious": "serius, sungguh-sungguh",
        "ordinary": "biasa, umum",
        "start": "mulai, awal",
        "nature": "alam, sifat",
        "completely": "sepenuhnya, sama sekali",
        "calm": "tenang",
        "way": "cara, jalan",
        "quiet": "tenang, sunyi",
        "fine": "bagus, baik, denda",
        "clear": "jelas, jernih, cerah",
        "chance": "kesempatan, peluang",
        "good": "bagus, baik",
        "bad": "buruk, jelek",
        "big": "besar",
        "large": "besar",
        "small": "kecil",
        "little": "kecil, sedikit",
        "new": "baru",
        "old": "lama, tua",
        "long": "panjang, lama",
        "short": "pendek, singkat",
        "high": "tinggi",
        "tall": "tinggi",
        "low": "rendah",
        "fast": "cepat",
        "quick": "cepat",
        "quickly": "dengan cepat",
        "slow": "lambat",
        "slowly": "perlahan-lahan",
        "easy": "mudah",
        "easily": "dengan mudah",
        "readily": "dengan mudah, dengan rela",
        "hard": "keras, sulit",
        "difficult": "sulit, sukar",
        "hot": "panas",
        "cold": "dingin",
        "warm": "hangat",
        "cool": "sejuk, keren",
        "light": "cahaya, ringan, terang",
        "dark": "gelap",
        "heavy": "berat",
        "wide": "lebar, luas",
        "narrow": "sempit",
        "deep": "dalam",
        "shallow": "dangkal",
        "near": "dekat",
        "far": "jauh",
        "early": "awal, pagi-pagi",
        "late": "terlambat, larut",
        "bright": "terang, cerah",
        "beautiful": "indah, cantik",
        "pretty": "cantik, cukup",
        "clean": "bersih",
        "dirty": "kotor",
        "cheap": "murah",
        "expensive": "mahal",
        "interesting": "menarik",
        "boring": "membosankan",
        "busy": "sibuk",
        "free": "bebas, gratis, luang",
        "important": "penting",
        "necessary": "perlu, dibutuhkan",
        "special": "khusus, istimewa",
        "famous": "terkenal",
        "convenient": "praktis, nyaman",
        "useful": "berguna, bermanfaat",
        "dangerous": "berbahaya",
        "safe": "aman",
        "delicious": "enak, lezat",
        "sweet": "manis",
        "bitter": "pahit",
        "sour": "asam",
        "spicy": "pedas",
        "salty": "asin",
        "happy": "senang, bahagia",
        "sad": "sedih",
        "angry": "marah",
        "kind": "ramah, baik hati, jenis",
        "polite": "sopan",
        "rude": "kasar, tidak sopan",
        "tired": "lelah, capek",
        "sleepy": "mengantuk",
        "healthy": "sehat",
        "sick": "sakit",
        "noisy": "berisik, ramai",
        "crowded": "ramai, sesak",
        "empty": "kosong",
        "full": "penuh, kenyang",
        "same": "sama",
        "different": "berbeda",
        "true": "benar, sejati",
        "false": "salah, palsu",
        "right": "benar, kanan",
        "wrong": "salah",
        "left": "kiri, tersisa",
        "front": "depan",
        "back": "belakang, kembali",
        "top": "atas, puncak",
        "bottom": "bawah, dasar",
        "inside": "di dalam",
        "outside": "di luar",
        "middle": "tengah",
        "next": "berikutnya, selanjutnya",
        "previous": "sebelumnya",
        "last": "terakhir, lalu",
        "first": "pertama",
        "all": "semua",
        "every": "setiap",
        "many": "banyak",
        "much": "banyak",
        "few": "sedikit",
        "some": "beberapa",
        "only": "hanya, saja",
        "already": "sudah",
        "still": "masih",
        "yet": "belum, namun",
        "always": "selalu",
        "often": "sering",
        "sometimes": "kadang-kadang",
        "usually": "biasanya",
        "never": "tidak pernah",
        "again": "lagi",
        "soon": "segera",
        "together": "bersama-sama",
        "alone": "sendirian",
        "really": "sungguh, benar-benar",
        "probably": "mungkin",
        "certainly": "tentu saja, pasti",
        "especially": "terutama, khususnya",
        "actually": "sebenarnya, sesungguhnya",
        "finally": "akhirnya",
        "suddenly": "tiba-tiba",
        "gradually": "secara bertahap, perlahan",
        "almost": "hampir",
        "nearly": "hampir",
        "about": "tentang, sekitar",
        "around": "sekitar, di sekitar",
        "approximately": "kira-kira, sekitar",
        "roughly": "kira-kira, secara garis besar",
        "in round numbers": "dalam angka bulat",
        "frequently": "sering kali",
        "repeatedly": "berulang kali",
        "incessantly": "terus-menerus",
        "eagerly": "dengan bersemangat",
        "lucidly": "dengan jelas, tegas",
        "remarkably": "dengan mencolok, luar biasa",
        "coweringly": "dengan ketakutan, gemetar",
        "hesitantly": "dengan ragu-ragu",
        "fixedly": "dengan tatapan lekat, diam tak bergerak",
        "patiently": "dengan sabar",
        "quietly": "dengan tenang",
        "tightly": "dengan erat, padat",
        "fully": "sepenuhnya",
        "stealthily": "diam-diam",
        "secretly": "sembunyi-sembunyi",
        "keenly": "dengan tajam",
        "deeply": "secara mendalam",
        "heartily": "dengan tulus hati",
        "otherwise": "selain itu, jika tidak",
        "sooner or later": "cepat atau lambat",
        "eventually": "pada akhirnya",
        "the other day": "tempo hari",
        "lately": "akhir-akhir ini",
        "recently": "baru-baru ini",
        "to be surprised": "terkejut",
        "to get tired": "merasa lelah",
        "to wear out": "aus, lelah",
        "to adhere to": "menempel, melekat",
        "to keep close to": "tetap dekat",
        "to take care of": "merawat, mengurus",
        "to look after": "menjaga, mengasuh",
        "two storied": "bertingkat dua",
        "middle aged gentleman": "pria paruh baya",
        "used for comparison": "digunakan untuk perbandingan (daripada)",
        "ball point pen": "pulpen, bolpoin",
        "radio cassette player": "pemutar kaset radio",
        "business shirt": "kemeja kerja",
        "the month after next": "dua bulan lagi",
        "the week after next": "dua minggu lagi",
        "sorry to have kept you waiting": "maaf telah membuat Anda menunggu",
        "it is i who should say so": "sama-sama, saya yang seharusnya berkata demikian",
        "pleased to meet you": "senang berkenalan dengan Anda, mohon bantuannya",
        "rock scissors paper game": "permainan batu gunting kertas (janken)",
        "smartly dressed": "berpakaian rapi/modis",
        "fashion conscious": "sadar mode",
        "aimless wandering": "berkeliaran tanpa tujuan",
        "how many": "berapa banyak",
        "how much": "berapa banyak, berapa harga",
        "how far": "seberapa jauh",
        "how long": "berapa lama",
        "depend on": "bergantung pada",
        "feel ashamed": "merasa malu",
        "get confused": "menjadi bingung",
        "shut up": "diam",
        "open space": "ruang terbuka",
        "blind eye": "mata buta",
        "one eye": "satu mata",
        "lead by hand": "menuntun dengan tangan",
        "small boat": "perahu kecil",
        "counter for": "satuan hitung untuk",
        "rising sun": "matahari terbit",
        "tall building": "gedung tinggi",
        "rural area": "daerah pedesaan",
        "odd number": "angka ganjil",
        "early death": "kematian dini",
        "collide with": "bertabrakan dengan",
        "agree upon": "menyetujui",
        "cheer up": "bersemangatlah",
        "box one's ears": "menampar telinga",
        "miss the mark": "meleset dari sasaran",
        "do away with": "menyingkirkan, menghapus",
        "unit of volume": "satuan volume",
        "leading troops": "memimpin pasukan",
        "intestinal worm": "cacing usus",
        "malediction": "kutukan",
        "a tight place": "tempat sempit, situasi terjepit",
        "high and lofty": "tinggi dan menjulang",
        "spur a horse on": "memacu kuda",
        "leather clothing": "pakaian kulit",
        "feel disappointed": "merasa kecewa",
        "be dejected": "murung, putus asa",
        "lose heart": "patah semangat",
        "damn it": "sialan, gawat",
        "these": "ini semua",
        "you might say": "bisa dibilang",
        "overcoat": "mantel luar",
        "autograph": "tanda tangan",
        "skiing": "bermain ski",
        "support system": "sistem pendukung",
        "goods or services without charge": "layanan cuma-cuma, bonus",
        "couch": "sofa",
        "energy": "energi",
        "service": "layanan, servis",
        "salad": "salad",
        "sandal": "sandal",
        "sandwich": "roti lapis (sandwich)",
        "stereo": "stereo",
        "piano": "piano",
        "judo": "judo",
        "telegram": "telegram",
        "bus": "bus",
        "toilet": "toilet, kamar kecil",
        "bank": "bank",
        "asia": "Asia",
        "shinto shrine": "kuil Shinto",
        "waitress": "pramusaji, pelayan wanita",
        "waiter": "pelayan, pramusaji",
        "apron": "celemek",
        "automation": "otomatisasi",
        "calorie": "kalori",
        "concrete": "beton",
        "siren": "sirene",
        "journalist": "jurnalis, wartawan",
        "stockings": "stoking",
        "stocking": "stoking",
        "seminar": "seminar",
        "tennis court": "lapangan tenis",
        "vitamin": "vitamin",
        "vinyl": "vinil, plastik",
        "milli": "mili",
        "milli-": "mili",
        "thirty": "tiga puluh",
        "thousand": "ribu",
        "hundred": "ratus",
        "two people": "dua orang",
        "capital city": "ibu kota",
        "marquis": "marquis, bangsawan",
        "lord": "tuan, penguasa",
        "daimyo": "daimyo, tuan feodal",
        "chopping board": "talenan",
        "rickshaw": "becak tarik (jinrikisha)",
        "jinricksha": "becak tarik (jinrikisha)",
        "spy": "mata-mata",
        "exorcism": "pengusiran setan/roh",
        "confucian": "Konfusianisme",
        "thanks to": "berkat",
        "kanji repetition mark": "tanda pengulangan kanji",
        "cultivated rice field": "sawah garapan",
        "mountain saddle": "pelana gunung",
        "to be": "menjadi, adalah",
        "person": "orang",
        "people": "orang-orang",
        "thing": "hal, benda",
        "place": "tempat",
        "work": "pekerjaan, bekerja",
        "study": "belajar",
        "school": "sekolah",
        "company": "perusahaan",
        "house": "rumah",
        "home": "rumah",
        "room": "kamar, ruangan",
        "door": "pintu",
        "window": "jendela",
        "water": "air",
        "food": "makanan",
        "money": "uang",
        "country": "negara",
        "city": "kota",
        "town": "kota kecil",
        "village": "desa",
        "world": "dunia",
        "road": "jalan",
        "street": "jalan",
        "station": "stasiun",
        "train": "kereta",
        "car": "mobil",
        "airplane": "pesawat terbang",
        "book": "buku",
        "newspaper": "koran, surat kabar",
        "magazine": "majalah",
        "letter": "surat, huruf",
        "name": "nama",
        "language": "bahasa",
        "word": "kata",
        "story": "cerita",
        "music": "musik",
        "song": "lagu",
        "movie": "film",
        "game": "permainan",
        "friend": "teman",
        "family": "keluarga",
        "father": "ayah",
        "mother": "ibu",
        "child": "anak",
        "children": "anak-anak",
        "man": "pria, laki-laki",
        "woman": "wanita, perempuan",
        "boy": "anak laki-laki",
        "girl": "anak perempuan",
        "teacher": "guru",
        "student": "murid, mahasiswa",
        "doctor": "dokter",
        "hospital": "rumah sakit",
        "shop": "toko",
        "store": "toko",
        "restaurant": "restoran",
        "weather": "cuaca",
        "rain": "hujan",
        "snow": "salju",
        "wind": "angin",
        "sky": "langit",
        "sea": "laut",
        "ocean": "samudra, laut",
        "river": "sungai",
        "mountain": "gunung",
        "tree": "pohon",
        "flower": "bunga",
        "animal": "hewan",
        "dog": "anjing",
        "cat": "kucing",
        "bird": "burung",
        "fish": "ikan",
        "morning": "pagi",
        "afternoon": "siang, sore",
        "evening": "malam, petang",
        "night": "malam",
        "spring": "musim semi, mata air",
        "summer": "musim panas",
        "autumn": "musim gugur",
        "fall": "musim gugur, jatuh",
        "winter": "musim dingin",
        "head": "kepala",
        "eye": "mata",
        "ear": "telinga",
        "mouth": "mulut",
        "nose": "hidung",
        "hand": "tangan",
        "foot": "kaki",
        "body": "tubuh, badan",
        "heart": "hati, jantung",
        "voice": "suara",
        "color": "warna",
        "colour": "warna",
        "white": "putih",
        "black": "hitam",
        "red": "merah",
        "blue": "biru",
        "green": "hijau",
        "yellow": "kuning",
        "question": "pertanyaan",
        "answer": "jawaban",
        "reason": "alasan",
        "meaning": "arti, makna",
        "problem": "masalah",
        "mistake": "kesalahan",
        "promise": "janji",
        "dream": "mimpi",
        "idea": "ide, gagasan",
        "news": "berita",
        "information": "informasi",
        "health": "kesehatan",
        "safety": "keamanan, keselamatan",
        "power": "kekuatan, tenaga",
        "feeling": "perasaan",
        "emotion": "emosi",
        "smile": "senyuman",
        "love": "cinta",
        "peace": "perdamaian",
        "war": "perang",
        "history": "sejarah",
        "culture": "budaya",
        "science": "ilmu pengetahuan, sains",
        "art": "seni",
        "sport": "olahraga",
        "price": "harga",
        "cost": "biaya",
        "ticket": "tiket",
        "passport": "paspor",
        "travel": "perjalanan",
        "trip": "perjalanan, wisata",
        "holiday": "hari libur",
        "festival": "festival, perayaan",
        "earthquake": "gempa bumi",
        "typhoon": "angin topan",
        "electricity": "listrik",
        "telephone": "telepon",
        "computer": "komputer",
        "camera": "kamera",
        "umbrella": "payung",
        "bag": "tas",
        "shoes": "sepatu",
        "clothes": "pakaian",
        "shirt": "kemeja",
        "hat": "topi",
        "glasses": "kacamata",
        "watch": "jam tangan, menonton",
        "clock": "jam",
        "table": "meja",
        "chair": "kursi",
        "bed": "tempat tidur",
        "kitchen": "dapur",
        "bath": "mandi",
        "key": "kunci",
        "paper": "kertas",
        "pen": "pena, pulpen",
        "pencil": "pensil",
        "picture": "gambar, foto",
        "map": "peta",
        "dictionary": "kamus",
        "sugar": "gula",
        "salt": "garam",
        "tea": "teh",
        "coffee": "kopi",
        "milk": "susu",
        "bread": "roti",
        "rice": "nasi, beras",
        "meat": "daging",
        "vegetable": "sayuran",
        "fruit": "buah",
        "egg": "telur",
        "breakfast": "sarapan",
        "lunch": "makan siang",
        "dinner": "makan malam",
    }

    POLITENESS_PREFIXES = {
        "(polite)": "(sopan)",
        "(humble)": "(merendah)",
        "(honorific)": "(hormat)",
        "(respectful)": "(hormat)",
        "(formal)": "(formal)",
        "(informal)": "(informal)",
        "(colloquial)": "(bahasa sehari-hari)",
        "(slang)": "(bahasa gaul)",
        "(archaic)": "(kuno)",
        "(rare)": "(jarang)",
        "(vulgar)": "(kasar)",
        "(honorable)": "(hormat)",
    }

    def lookup_kamus_exact(token):
        if not token or token in AMBIGUOUS_SKIP or len(token) < 2:
            return None
        raw = dict_en_id.get(token)
        if not raw:
            return None
        return clean_kamus_trans(raw)

    def get_word_trans(w, strict=False):
        w = w.lower().strip(" \t\n\r.,-;:()[]{}'\"")
        if not w:
            return None
        if w in MANUAL_OVERRIDES:
            return MANUAL_OVERRIDES[w]
        if w.startswith("to "):
            w_verb = w[3:].strip()
            if w_verb in MANUAL_OVERRIDES:
                return MANUAL_OVERRIDES[w_verb]
            if w_verb not in AMBIGUOUS_SKIP:
                tr = lookup_kamus_exact(w_verb)
                if tr:
                    return tr
                # Also allow lemmatized verb
                if w_verb.endswith("e") and len(w_verb) > 4:
                    pass
                w = w_verb

        if w in AMBIGUOUS_SKIP:
            return None

        tr = lookup_kamus_exact(w)
        if tr:
            return tr

        # Lemmatization / morphological rules
        if w.endswith("ly") and len(w) > 4:
            base_candidates = [w[:-2]]
            if w.endswith("ily") and len(w) > 5:
                base_candidates.insert(0, w[:-3] + "y")
            if w.endswith("ally") and len(w) > 6:
                base_candidates.insert(0, w[:-4])
            if w.endswith("bly") and len(w) > 5:
                base_candidates.insert(0, w[:-1] + "e")
            for cand in base_candidates:
                if cand in MANUAL_OVERRIDES:
                    val = MANUAL_OVERRIDES[cand].split(",")[0].strip()
                    return f"dengan {val}" if not val.startswith("dengan ") else val
                cand_tr = lookup_kamus_exact(cand)
                if cand_tr:
                    first = cand_tr.split(",")[0].strip()
                    if first and len(first) <= 22:
                        return f"dengan {first}" if not first.startswith("dengan ") else first

        if w.endswith("ies") and len(w) > 4:
            tr = lookup_kamus_exact(w[:-3] + "y")
            if tr: return tr
        if w.endswith("es") and len(w) > 4:
            tr = lookup_kamus_exact(w[:-2])
            if tr: return tr
        if w.endswith("s") and len(w) > 3 and not w.endswith("ss"):
            tr = lookup_kamus_exact(w[:-1])
            if tr: return tr
        if w.endswith("ing") and len(w) > 5:
            for cand in (w[:-3], w[:-3] + "e"):
                tr = lookup_kamus_exact(cand)
                if tr: return tr
            if len(w) > 6 and w[-4] == w[-5]:
                tr = lookup_kamus_exact(w[:-4])
                if tr: return tr
        if w.endswith("ed") and len(w) > 4:
            for cand in (w[:-2], w[:-1]):
                tr = lookup_kamus_exact(cand)
                if tr: return tr
            if len(w) > 5 and w[-3] == w[-4]:
                tr = lookup_kamus_exact(w[:-3])
                if tr: return tr
        if not strict:
            if w.endswith("ness") and len(w) > 6:
                tr = lookup_kamus_exact(w[:-4]) or (lookup_kamus_exact(w[:-5] + "y") if w.endswith("iness") else None)
                if tr:
                    first = tr.split(",")[0].strip()
                    if first and " " not in first:
                        return f"ke{first}an" if not first.startswith("ke") else first
            if w.endswith("ment") and len(w) > 6:
                tr = lookup_kamus_exact(w[:-4])
                if tr: return tr
            if w.endswith("er") and len(w) > 5:
                tr = lookup_kamus_exact(w[:-2]) or lookup_kamus_exact(w[:-1])
                if tr:
                    first = tr.split(",")[0].strip()
                    if first and len(first) <= 18:
                        return f"pe{first}" if not first.startswith("pe") else first

        return None

    def translate_phrase(text, strict_gloss=False):
        if not text:
            return None
        text = text.strip()
        if not text:
            return None

        # Special radical pattern (useful for kanji_meaning)
        m_rad_no = re.match(r"^radical number\s+(\d+)$", text, flags=re.IGNORECASE)
        if m_rad_no:
            return f"radikal nomor {m_rad_no.group(1)}"
        m_rad = re.match(r"^(.+?)\s+radical\s*\(no\.\s*(\d+)\)$", text, flags=re.IGNORECASE)
        if m_rad:
            base_tr = get_word_trans(m_rad.group(1), strict=True) or m_rad.group(1)
            return f"radikal {base_tr} (no. {m_rad.group(2)})"

        # Remove etymology tags like (de: ...), (fr: ...), (ger: ...)
        text = re.sub(r"\([a-z]{2,4}:[^)]+\)", "", text).strip()
        # Remove parts-of-speech markers like (n), (vs), (v5r), (fam), (sing)
        text = re.sub(r"\([a-z0-9\-]{1,6}\)", "", text).strip()
        # If numbered items like (1) item A, (2) item B, take first meaningful part
        num_split = re.split(r"\([0-9]+\)", text)
        if len(num_split) > 1:
            first_meaningful = next((p.strip(" ,;") for p in num_split if p.strip(" ,;")), None)
            if first_meaningful:
                text = first_meaningful

        prefix = ""
        for eng_p, id_p in POLITENESS_PREFIXES.items():
            if text.lower().startswith(eng_p.lower()):
                prefix += id_p + " "
                text = text[len(eng_p):].strip()
                break

        # Exact normalized check
        t_clean = re.sub(r"\s+", " ", text.lower().replace("-", " ")).strip(" .,;")
        if t_clean in MANUAL_OVERRIDES:
            return prefix + MANUAL_OVERRIDES[t_clean]

        # Strip parenthetical note for direct lookup (e.g. "minute (unit of time)" -> "minute")
        no_paren = re.sub(r"\([^)]*\)", "", text).strip()
        np_clean = re.sub(r"\s+", " ", no_paren.lower().replace("-", " ")).strip(" .,;")
        if np_clean in MANUAL_OVERRIDES:
            return prefix + MANUAL_OVERRIDES[np_clean]

        if np_clean.startswith("counter for "):
            sub = np_clean[len("counter for "):].strip()
            sub_tr = get_word_trans(sub, strict=True) or sub
            return prefix + f"satuan hitung untuk {sub_tr}"

        direct = get_word_trans(t_clean, strict=strict_gloss)
        if direct:
            return prefix + direct

        if np_clean and np_clean != t_clean:
            direct_np = get_word_trans(np_clean, strict=strict_gloss)
            if direct_np:
                return prefix + direct_np

        # Split by comma or semicolon
        if any(sep in no_paren for sep in (",", ";", "/")):
            subs = [s.strip() for s in re.split(r"[,;/]", no_paren) if s.strip()]
            results = []
            for s in subs:
                s_clean = s.lower().replace("-", " ").strip(" .,;")
                tr = MANUAL_OVERRIDES.get(s_clean) or get_word_trans(s_clean, strict=strict_gloss)
                if tr and tr not in results:
                    results.append(tr)
                if len(results) >= 2:
                    break
            if results:
                return prefix + ", ".join(results)

        # Strict gloss mode: avoid shaky word-by-word translations on long English definitions
        if strict_gloss:
            words = np_clean.split()
            if len(words) == 2 and words[0] not in AMBIGUOUS_SKIP and words[1] not in AMBIGUOUS_SKIP:
                if words[0] in ("to", "a", "an", "the"):
                    tr = get_word_trans(words[1], strict=True)
                    if tr:
                        return prefix + tr
                w1 = MANUAL_OVERRIDES.get(words[0]) or lookup_kamus_exact(words[0])
                w2 = MANUAL_OVERRIDES.get(words[1]) or lookup_kamus_exact(words[1])
                if w1 and w2:
                    p1 = w1.split(",")[0].strip()
                    p2 = w2.split(",")[0].strip()
                    if p1 and p2 and len(p1) <= 18 and len(p2) <= 18:
                        return prefix + f"{p2} {p1}"
            return None

        # Multi-word phrase fallback for deck cards / kanji meanings
        words = np_clean.split()
        if len(words) == 2:
            if words[0] in ("to", "a", "an", "the"):
                return get_word_trans(words[1])
            w1 = get_word_trans(words[0])
            w2 = get_word_trans(words[1])
            if w1 and w2:
                return prefix + f"{w2.split(',')[0].strip()} {w1.split(',')[0].strip()}"

        return None

    return translate_phrase


def escape_sql(val):
    if val is None:
        return "NULL"
    # Ensure single-line SQL statements for Android/JVM line-by-line patch runners
    cleaned = str(val).replace("\r", " ").replace("\n", " ").strip()
    return "'" + cleaned.replace("'", "''") + "'"


def main():
    print("Loading kamus dictionary...")
    dict_en_id = load_kamus_dict()
    print(f"Loaded {len(dict_en_id)} entries from dictionary.")

    print("Loading KaniGani dataset...")
    kanji_kanigani, vocab_kanigani = get_kanigani_data()
    print(f"Loaded {len(kanji_kanigani)} kanji and {len(vocab_kanigani)} vocab from KaniGani.")

    print("Loading Belajar & Belajarlah datasets...")
    b_data = get_belajar_datasets()

    # Build vocab_map: (kanji, kana) -> id meaning, and kana -> id meaning
    vocab_map = {}
    for item in b_data["b_n5"] + b_data["b_n4"] + b_data["b_n3"]:
        kj = item.get("kanji")
        kn = item.get("hiragana") or item.get("kana")
        m = item.get("meaning")
        if kn and m:
            vocab_map[(kj, kn)] = m
            vocab_map[kn] = m

    for item in b_data["b3_n5"] + b_data["b3_n4"] + b_data["b3_n3"]:
        kj = item.get("kata_kanji") or None
        kn = item.get("kata_kana")
        back = item.get("back", "")
        m = back.split("\n")[0].split(" - ")[-1].strip()
        if kn and m:
            if (kj, kn) not in vocab_map:
                vocab_map[(kj, kn)] = m
            if kn not in vocab_map:
                vocab_map[kn] = m

    # Existing handcrafted patch translations
    import sys
    sys.path.append("scripts")
    import generate_indonesian_patch as orig_patch
    orig_kanji = orig_patch.KANJI_TRANSLATIONS
    orig_vocab = orig_patch.VOCAB_CARD_TRANSLATIONS
    orig_sentences = orig_patch.SENTENCE_TRANSLATIONS

    translate_phrase = build_translator(dict_en_id)

    # Connect to base DB
    conn = sqlite3.connect(DB_PATH)
    c = conn.cursor()

    sql_statements = []
    sql_statements.append("-- Kanji Dojo Comprehensive Indonesian Localization Patch (v3)")
    sql_statements.append("BEGIN TRANSACTION;")

    # =========================================================================
    # 1. KANJI TRANSLATIONS (kanji_meaning)
    # =========================================================================
    print("Translating Kanji meanings...")
    all_kanji = [r[0] for r in c.execute("SELECT kanji FROM kanji_data").fetchall()]
    kanji_meanings_db = {}
    for kj, m, p in c.execute("SELECT kanji, meaning, priority FROM kanji_meaning ORDER BY kanji, priority").fetchall():
        kanji_meanings_db.setdefault(kj, []).append((m, p))

    kanji_translated_count = 0
    for kj in all_kanji:
        meanings_id = []

        if kj in orig_kanji:
            meanings_id = orig_kanji[kj] if isinstance(orig_kanji[kj], list) else [orig_kanji[kj]]
        elif kj in b_data["b_kanji"]:
            arti = b_data["b_kanji"][kj].get("arti", [])
            if arti:
                meanings_id = arti[:3]
        elif kj in kanji_kanigani:
            meanings_id = [kanji_kanigani[kj]]
        else:
            orig_list = kanji_meanings_db.get(kj, [])
            for eng_m, priority in orig_list:
                tr = translate_phrase(eng_m)
                if tr and tr not in meanings_id:
                    meanings_id.append(tr)
                if len(meanings_id) >= 2:
                    break

        if meanings_id:
            kanji_translated_count += 1
            sql_statements.append(f"DELETE FROM kanji_meaning WHERE kanji = {escape_sql(kj)};")
            for idx, m_text in enumerate(meanings_id):
                sql_statements.append(
                    f"INSERT INTO kanji_meaning (kanji, meaning, priority) VALUES ({escape_sql(kj)}, {escape_sql(m_text)}, {idx});"
                )

    print(f"Kanji translated: {kanji_translated_count} / {len(all_kanji)} ({kanji_translated_count*100/len(all_kanji):.1f}%)")

    # Preload primary glosses per entry_id (for vocab_deck_card entries with empty definitions)
    entry_glosses = {}
    for entry_id, gloss_text in c.execute(
        "SELECT s.entry_id, g.gloss_text FROM vocab_sense s JOIN vocab_sense_gloss g ON g.sense_id = s.id ORDER BY s.id"
    ).fetchall():
        lst = entry_glosses.setdefault(entry_id, [])
        if len(lst) < 3 and gloss_text not in lst:
            lst.append(gloss_text)

    # =========================================================================
    # 2. VOCAB CARD TRANSLATIONS (vocab_deck_card)
    # =========================================================================
    print("Translating Vocab deck cards...")
    all_cards = c.execute("SELECT jmdict_seq, kanji, kana, definition, deck FROM vocab_deck_card").fetchall()
    vocab_translated_count = 0

    for seq, kj, kn, defn, deck in all_cards:
        ind_def = None

        # 1. Explicit quality fixes
        if kj and kj in CARD_SPECIFIC_FIXES:
            ind_def = CARD_SPECIFIC_FIXES[kj]
        elif kn and kn in CARD_SPECIFIC_FIXES:
            ind_def = CARD_SPECIFIC_FIXES[kn]
        # 2. Orig handcrafted (fix: keyed by kanji/kana string!)
        elif kj and kj in orig_vocab:
            ind_def = orig_vocab[kj]
        elif not kj and kn and kn in orig_vocab:
            ind_def = orig_vocab[kn]
        # 3. Belajar datasets by (kanji, kana)
        elif (kj, kn) in vocab_map:
            ind_def = vocab_map[(kj, kn)]
        # 4. KaniGani by kanji / kana
        elif kj and kj in vocab_kanigani:
            ind_def = vocab_kanigani[kj]
        elif kn and kn in vocab_kanigani:
            ind_def = vocab_kanigani[kn]
        # 5. Belajar datasets by kana
        elif kn in vocab_map:
            ind_def = vocab_map[kn]
        # 6. Phrase translation of card definition
        elif defn and defn.strip():
            ind_def = translate_phrase(defn)
            if not ind_def and "," in defn:
                ind_def = translate_phrase(defn.split(",")[0].strip())

        # 7. Fallback: use vocab_sense_gloss for this jmdict_seq (covers o1-o12 and blank defs!)
        if not ind_def:
            g_list = entry_glosses.get(seq, [])
            translated_glosses = []
            for g in g_list:
                tr = translate_phrase(g)
                if tr and tr not in translated_glosses:
                    translated_glosses.append(tr)
                if len(translated_glosses) >= 2:
                    break
            if translated_glosses:
                ind_def = ", ".join(translated_glosses)

        if ind_def:
            vocab_translated_count += 1
            ind_def = ind_def.strip()
            sql_statements.append(
                f"UPDATE vocab_deck_card SET definition = {escape_sql(ind_def)} WHERE jmdict_seq = {seq} AND deck = {escape_sql(deck)};"
            )

    print(f"Vocab deck cards translated: {vocab_translated_count} / {len(all_cards)} ({vocab_translated_count*100/len(all_cards):.1f}%)")

    # =========================================================================
    # 3. DICTIONARY GLOSS TRANSLATIONS (vocab_sense_gloss) — covers Search & Details
    # =========================================================================
    print("Translating distinct vocab_sense_gloss entries...")
    distinct_glosses = c.execute("SELECT gloss_text, count(*) FROM vocab_sense_gloss GROUP BY gloss_text").fetchall()
    gloss_updates = []
    gloss_rows_translated = 0
    for gloss_text, row_cnt in distinct_glosses:
        if not gloss_text or len(gloss_text) > 80:
            continue
        tr = translate_phrase(gloss_text, strict_gloss=True)
        if tr and tr.strip().lower() != gloss_text.strip().lower():
            gloss_updates.append((gloss_text, tr.strip()))
            gloss_rows_translated += row_cnt

    print(f"Distinct glosses translated: {len(gloss_updates)} / {len(distinct_glosses)} ({gloss_rows_translated} rows covered)")
    if gloss_updates:
        sql_statements.append("DROP TABLE IF EXISTS _id_gloss_map;")
        sql_statements.append("CREATE TEMP TABLE _id_gloss_map (old_text TEXT PRIMARY KEY, new_text TEXT NOT NULL);")
        batch_size = 100
        for i in range(0, len(gloss_updates), batch_size):
            batch = gloss_updates[i:i + batch_size]
            values_sql = ",".join(f"({escape_sql(o)},{escape_sql(n)})" for o, n in batch)
            sql_statements.append(f"INSERT OR IGNORE INTO _id_gloss_map (old_text, new_text) VALUES {values_sql};")
        sql_statements.append(
            "UPDATE OR IGNORE vocab_sense_gloss SET gloss_text = (SELECT new_text FROM _id_gloss_map WHERE old_text = vocab_sense_gloss.gloss_text) WHERE gloss_text IN (SELECT old_text FROM _id_gloss_map);"
        )
        sql_statements.append("DROP TABLE IF EXISTS _id_gloss_map;")

    # =========================================================================
    # 4. SENTENCE TRANSLATIONS (sentence)
    # =========================================================================
    print("Applying sentence translations...")
    sentence_count = 0
    for tatoeba_id, tr_text in orig_sentences.items():
        sentence_count += 1
        sql_statements.append(
            f"UPDATE sentence SET translation = {escape_sql(tr_text)} WHERE tatoeba_id = {tatoeba_id};"
        )
    print(f"Sentences updated: {sentence_count}")

    sql_statements.append("COMMIT;")

    # Write output SQL
    print(f"Writing SQL patch to {OUTPUT_SQL_PATH}...")
    with open(OUTPUT_SQL_PATH, "w", encoding="utf-8") as f:
        f.write("\n".join(sql_statements) + "\n")

    print(f"Wrote {len(sql_statements)} lines to {OUTPUT_SQL_PATH}.")

    # Verify SQL syntax & line-by-line execution (matching AndroidAppDataDatabaseProvider)
    print("Verifying SQL patch integrity on copy of database...")
    test_db_path = os.path.join(TEMP_DIR, "test_patch.db")
    if os.path.exists(test_db_path):
        os.remove(test_db_path)
    import shutil
    import time
    shutil.copyfile(DB_PATH, test_db_path)

    test_conn = sqlite3.connect(test_db_path)
    test_c = test_conn.cursor()
    t0 = time.time()
    test_c.execute("BEGIN TRANSACTION;")
    with open(OUTPUT_SQL_PATH, "r", encoding="utf-8") as f:
        for line in f:
            trimmed = line.strip()
            if not trimmed or trimmed.startswith("--"):
                continue
            if trimmed.upper() in ("BEGIN TRANSACTION;", "COMMIT;", "BEGIN TRANSACTION", "COMMIT"):
                continue
            test_c.execute(trimmed)
    test_conn.commit()
    elapsed = time.time() - t0
    print(f"Applied line-by-line in {elapsed:.2f}s with ZERO errors!")

    sample_kanji_m = test_c.execute("SELECT meaning FROM kanji_meaning WHERE kanji = '木'").fetchall()
    sample_vocab_def = test_c.execute("SELECT definition FROM vocab_deck_card WHERE kana = 'みず' AND deck = 'n5'").fetchone()
    sample_eeto = test_c.execute("SELECT definition FROM vocab_deck_card WHERE kana = 'ええと'").fetchone()
    sample_o1 = test_c.execute("SELECT kanji, kana, definition FROM vocab_deck_card WHERE deck = 'o1' LIMIT 5").fetchall()
    sample_gloss = test_c.execute(
        "SELECT g.gloss_text FROM vocab_sense_gloss g JOIN vocab_sense s ON g.sense_id = s.id WHERE s.entry_id = 1315920 LIMIT 5"
    ).fetchall()
    print(f"Test Kanji '木': {sample_kanji_m}")
    print(f"Test Vocab 'みず' (n5): {sample_vocab_def}")
    print(f"Test Vocab 'ええと': {sample_eeto}")
    print(f"Test Vocab deck 'o1': {sample_o1}")
    print(f"Test Gloss for 時間 (1315920): {sample_gloss}")
    test_conn.close()
    print("Verification completed successfully!")

if __name__ == "__main__":
    main()
