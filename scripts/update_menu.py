#!/usr/bin/env python3
"""Διαβάζει τις εικόνες του μενού του ΔΠΘ και ενημερώνει το menu.json.

Πηγές: η σελίδα του αναδόχου και όσες εικόνες βάλεις στον φάκελο manual_menu/.
Χρειάζεται μόνο Python 3.10+ και τη μεταβλητή περιβάλλοντος GEMINI_API_KEY.
"""
import base64
import hashlib
import json
import os
import re
import sys
import time
import unicodedata
import urllib.error
import urllib.request
from datetime import date, datetime, timedelta
from pathlib import Path
from urllib.parse import urljoin

ROOT = Path(__file__).resolve().parent.parent
MENU_FILE = ROOT / "app/src/main/assets/menu.json"
STATE_FILE = ROOT / "scripts/verified_images.json"  # όσες διαβάστηκαν με διπλό έλεγχο
OLD_STATE_FILE = ROOT / "scripts/processed_images.json"
MANUAL_DIR = ROOT / "manual_menu"

WORDS_FILE = ROOT / "scripts/words.txt"

PAGE_URL = os.environ.get("MENU_PAGE_URL", "https://www.kobatsiaris.gr/menu-duth")
# Αν ένα μοντέλο είναι φορτωμένο ή καταργηθεί, δοκιμάζεται το επόμενο
MODELS = ["gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite"]
if os.environ.get("GEMINI_MODEL"):
    MODELS.insert(0, os.environ["GEMINI_MODEL"])
RANK = list(MODELS)  # σειρά προτίμησης όταν οι αναγνώσεις διαφωνούν
MAX_SECONDS = 13 * 60  # μετά από τόσο δεν ξεκινά νέα προσπάθεια (όριο workflow: 20 λεπτά)
STARTED = time.monotonic()
API_BASE = os.environ.get(
    "GEMINI_API_BASE", "https://generativelanguage.googleapis.com/v1beta"
)
KEEP_DAYS = 60  # εβδομάδες που τελείωσαν πριν από τόσες μέρες αφαιρούνται
DAYS = ["Δευ", "Τρι", "Τετ", "Πεμ", "Παρ", "Σαβ", "Κυρ"]
MIME = {".png": "image/png", ".jpg": "image/jpeg", ".jpeg": "image/jpeg", ".webp": "image/webp"}

PROMPT = """Η εικόνα είναι το εβδομαδιαίο μενού φοιτητικής λέσχης: πίνακας με 7 στήλες,
Δευτέρα έως Κυριακή. Αντέγραψε τα περιεχόμενα στο JSON που ζητείται.

Κανόνες:
- Αν η εικόνα δεν είναι τέτοιος πίνακας, βάλε isMenu=false και άδεια λίστα days.
- weekStart και weekEnd: οι ημερομηνίες του τίτλου, σε μορφή ΗΗ/ΜΜ/ΕΕΕΕ.
- days: ακριβώς 7 στοιχεία, με τη σειρά Δευ, Τρι, Τετ, Πεμ, Παρ, Σαβ, Κυρ.
- lunch είναι το ΓΕΥΜΑ και dinner το ΔΕΙΠΝΟ. Αγνόησε το πρωινό.
- firstMeal: το «Πρώτο Πιάτο».
- mainMeals: όλα τα «Κυρίως Πιάτο» της στήλης, ένα στοιχείο ανά κελί.
- sideDishes: το τυρί, αν το κελί δεν είναι κενό, και μετά το ψωμί.
- salads: η γραμμή της σαλάτας. dessert: το φρούτο ή το γλυκό.
- Πρόσεξε να μη μετακινηθεί πιάτο σε διπλανή στήλη. Κενό κελί σημαίνει ότι δεν υπάρχει.
- Έλεγξε τη γραμμή του τυριού ξεχωριστά για κάθε στήλη. Σε κάποιες το κελί είναι κενό.
- Ένωσε λέξεις που έσπασαν από τη στοίχιση («φο ύρνου» γίνεται «φούρνου»), αφαίρεσε
  τους αστερίσκους και μη συμπληρώσεις τίποτα που δεν φαίνεται.
- closed=true μόνο αν η λέσχη είναι κλειστή εκείνη τη μέρα ή η στήλη είναι όλη κενή."""

_STR = {"type": "string"}
_LIST = {"type": "array", "items": _STR}
_MEAL = {
    "type": "object",
    "properties": {
        "firstMeal": _STR, "mainMeals": _LIST, "sideDishes": _LIST,
        "salads": _LIST, "dessert": _STR,
    },
    "required": ["firstMeal", "mainMeals", "sideDishes", "salads", "dessert"],
}
SCHEMA = {
    "type": "object",
    "properties": {
        "isMenu": {"type": "boolean"}, "weekStart": _STR, "weekEnd": _STR,
        "days": {"type": "array", "items": {
            "type": "object",
            "properties": {"day": {"type": "string", "enum": DAYS}, "closed": {"type": "boolean"},
                           "lunch": _MEAL, "dinner": _MEAL},
            "required": ["day", "closed", "lunch", "dinner"],
        }},
    },
    "required": ["isMenu", "weekStart", "weekEnd", "days"],
}


class MenuError(Exception):
    """Το αποτέλεσμα δεν είναι αξιόπιστο και δεν πρέπει να δημοσιευτεί."""


def http(url, data=None, headers=None, tries=3, timeout=60):
    headers = {"User-Agent": "katipsinetai-menu-bot", **(headers or {})}
    for attempt in range(tries):
        try:
            req = urllib.request.Request(url, data=data, headers=headers)
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return resp.read()
        except urllib.error.HTTPError as err:
            if err.code not in (429, 500, 502, 503, 504) or attempt == tries - 1:
                raise
        except (urllib.error.URLError, TimeoutError):
            if attempt == tries - 1:
                raise
        time.sleep(15 * (attempt + 1))


def find_image_urls(html):
    found = re.findall(r'src="([^"]*/portal-img/[^"]+\.(?:png|jpe?g|webp))"', html, re.I)
    return list(dict.fromkeys(urljoin(PAGE_URL, src) for src in found))


class Unavailable(MenuError):
    """Το μοντέλο δεν απάντησε, αξίζει να δοκιμαστεί άλλο."""


def google_error(err, api_key):
    """Ο λόγος που έδωσε η Google, χωρίς το κλειδί (τα logs είναι δημόσια)."""
    try:
        text = json.loads(err.read())["error"]["message"]
    except (KeyError, TypeError, ValueError, OSError):
        text = err.reason
    return re.sub(r"\s+", " ", str(text)).replace(api_key, "***")[:300]


def read_image(image, mime, api_key):
    """Δοκιμάζει όλα τα μοντέλα, δύο γύρους. Όποιο απαντήσει μπαίνει πρώτο για τις επόμενες."""
    last = MenuError("τελείωσε ο χρόνος, θα ξαναδοκιμαστεί στον επόμενο έλεγχο")
    for _ in range(2):
        for model in list(MODELS):
            if time.monotonic() - STARTED > MAX_SECONDS:
                raise last
            try:
                data = ask_model(model, image, mime, api_key)
            except Unavailable as err:
                print(f"  {err}")
                last = err
                continue
            MODELS.remove(model)
            MODELS.insert(0, model)
            return data, model
    raise last


def ask_model(model, image, mime, api_key):
    as_text = PROMPT + "\n\nΑπάντησε μόνο με JSON αυτού του σχήματος:\n" + json.dumps(SCHEMA)
    # Αν το API απορρίψει την πρώτη μορφή, δοκιμάζονται οι επόμενες
    # Η αντιγραφή πίνακα δεν θέλει πολλή «σκέψη», που κάνει την απάντηση να αργεί
    fast = {"thinkingConfig": {"thinkingLevel": "low"}}
    attempts = [
        (PROMPT, {"responseFormat": {"text": {"mimeType": "APPLICATION_JSON", "schema": SCHEMA}}, **fast}),
        (PROMPT, {"responseMimeType": "application/json", "responseJsonSchema": SCHEMA, **fast}),
        (as_text, {"responseMimeType": "application/json"}),
    ]
    url = f"{API_BASE}/models/{model}:generateContent"
    headers = {"Content-Type": "application/json", "x-goog-api-key": api_key}
    raw = None
    for prompt, config in attempts:
        body = json.dumps({
            "contents": [{"parts": [
                {"inlineData": {"mimeType": mime, "data": base64.b64encode(image).decode()}},
                {"text": prompt},
            ]}],
            "generationConfig": config,
        }).encode()
        try:
            raw = http(url, body, headers, tries=1, timeout=100)
            break
        except urllib.error.HTTPError as err:
            reason = google_error(err, api_key)
            if err.code in (404, 429) or err.code >= 500:
                raise Unavailable(f"{model}: {err.code} {reason}")
            print(f"  {model}: {err.code} {reason}")
            if err.code != 400 or "api key" in reason.lower():
                raise MenuError(f"Gemini {err.code}: {reason}")
        except OSError as err:
            raise Unavailable(f"{model}: δεν απάντησε εγκαίρως ({err})")
    if raw is None:
        raise MenuError(f"Gemini 400: {reason}")
    try:
        parts = json.loads(raw)["candidates"][0]["content"]["parts"]
        return json.loads("".join(p.get("text", "") for p in parts if not p.get("thought")))
    except (KeyError, IndexError, ValueError) as err:
        raise MenuError(f"μη αναμενόμενη απάντηση από το μοντέλο: {err!r}")


def no_accents(text):
    plain = unicodedata.normalize("NFD", text)
    return unicodedata.normalize("NFC", "".join(c for c in plain if not unicodedata.combining(c)))


def load_words():
    lines = WORDS_FILE.read_text("utf-8").splitlines() if WORDS_FILE.exists() else []
    words = [w.strip().lower() for w in lines if w.strip() and not w.startswith("#")]
    return {no_accents(w): w for w in words}


WORDS = load_words()  # άτονη μορφή -> σωστή μορφή


def one_letter_off(a, b):
    """True αν διαφέρουν σε ένα γράμμα, όχι το τελευταίο (εκεί αλλάζει απλώς η κατάληξη)."""
    if a[-1] != b[-1] or abs(len(a) - len(b)) > 1:
        return False
    if len(a) == len(b):
        return sum(x != y for x, y in zip(a, b)) == 1
    short, long = sorted((a, b), key=len)
    return any(long[:i] + long[i + 1:] == short for i in range(len(long)))


def fix_word(word):
    plain = no_accents(word.lower())
    right = WORDS.get(plain)
    if right is None and len(plain) >= 6:
        close = [w for key, w in WORDS.items() if one_letter_off(plain, key)]
        right = close[0] if len(close) == 1 else None
    if right is None or word == word.upper() and len(word) > 1:
        return word
    return right.capitalize() if word[0].isupper() else right


def fix_spelling(text):
    """Ενώνει σπασμένες λέξεις («φο ύρνου») και διορθώνει όσες μοιάζουν με γνωστές."""
    words = []
    for word in re.sub(r"\)(?=\w)", ") ", text).split():
        if words and words[-1].isalpha() and word.isalpha():
            known = [no_accents(w.lower()) in WORDS for w in (words[-1], word)]
            if not all(known) and no_accents((words[-1] + word).lower()) in WORDS:
                words[-1] += word
                continue
        words.append("και" if word == "κ" else word)
    return re.sub(r"[^\W\d_]+", lambda m: fix_word(m.group()), " ".join(words))


def clean(text):
    return re.sub(r"\s+", " ", str(text).replace("*", "")).strip()


def clean_meal(meal, where):
    def items(key):
        return [fix_spelling(c) for c in map(clean, meal[key]) if c]

    result = {
        "firstMeal": fix_spelling(clean(meal["firstMeal"])), "mainMeals": items("mainMeals"),
        "sideDishes": items("sideDishes"), "salads": items("salads"),
        "dessert": fix_spelling(clean(meal["dessert"])),
    }
    if not result["firstMeal"]:
        raise MenuError(f"{where}: λείπει το πρώτο πιάτο")
    if not 1 <= len(result["mainMeals"]) <= 4:
        raise MenuError(f"{where}: βρέθηκαν {len(result['mainMeals'])} κυρίως πιάτα")
    return result


def short_day(name):
    """«Τρίτη», «ΤΡΙ» και «Τρί» γίνονται όλα «Τρι»."""
    plain = unicodedata.normalize("NFD", clean(name))
    return "".join(c for c in plain if not unicodedata.combining(c))[:3].capitalize()


def fmt(day):
    return day.strftime("%d/%m/%Y")


def parse_date(text):
    return datetime.strptime(text.strip(), "%d/%m/%Y").date()


def build_week(data, today):
    """Ελέγχει την απάντηση και τη φέρνει στη μορφή που διαβάζει η εφαρμογή."""
    try:
        start, end = parse_date(data["weekStart"]), parse_date(data["weekEnd"])
        if start.weekday() != 0 or end != start + timedelta(days=6):
            raise MenuError(f"λάθος εβδομάδα: {fmt(start)} - {fmt(end)}")
        if not -60 <= (start - today).days <= 90:
            raise MenuError(f"η ημερομηνία {fmt(start)} απέχει πολύ από σήμερα")
        found = [d["day"] for d in data["days"]]
        if [short_day(name) for name in found] != DAYS:
            raise MenuError(f"δεν βρέθηκαν οι 7 ημέρες με τη σωστή σειρά, αλλά: {found}")
        days = {}
        for i, info in enumerate(data["days"]):
            if info["closed"]:
                continue
            # Η ημερομηνία υπολογίζεται εδώ, δεν την αποφασίζει το μοντέλο
            days[DAYS[i]] = {
                "date": fmt(start + timedelta(days=i)),
                "lunch": clean_meal(info["lunch"], f"{DAYS[i]} μεσημέρι"),
                "dinner": clean_meal(info["dinner"], f"{DAYS[i]} βράδυ"),
            }
    except (KeyError, TypeError, ValueError) as err:
        raise MenuError(f"ελλιπή δεδομένα: {err!r}")
    if not days:
        raise MenuError("όλες οι ημέρες βγήκαν κλειστές")
    return {"weekRange": f"{fmt(start)} - {fmt(end)}", "days": days}


def same(value):
    """Για σύγκριση: αγνοεί τόνους, κεφαλαία, κενά και το «κ» αντί για «και»."""
    if isinstance(value, list):
        return tuple(same(v) for v in value)
    if not isinstance(value, str):
        return value
    plain = unicodedata.normalize("NFD", value.lower())
    plain = "".join(c for c in plain if not unicodedata.combining(c))
    return "".join("και" if word == "κ" else word for word in plain.split())


def vote(values, where, doubts):
    """Η τιμή που συμφωνούν οι περισσότεροι. Σε ισοπαλία, του καλύτερου μοντέλου (πρώτη)."""
    keys = [same(v) for v in values]
    best = max(keys, key=keys.count)  # σε ισοπαλία η max κρατά την πρώτη
    if len(values) > 1 and keys.count(best) == 1:
        doubts.append(f"{where}: " + " ή ".join(str(v) for v in values))
    return values[keys.index(best)]


def combine(weeks, doubts):
    """Ενώνει τις αναγνώσεις της ίδιας εικόνας πεδίο προς πεδίο."""
    week_range = vote([w["weekRange"] for w in weeks], "εβδομάδα", doubts)
    weeks = [w for w in weeks if w["weekRange"] == week_range]
    days = {}
    for day in DAYS:
        if not vote([day in w["days"] for w in weeks], f"{day} ανοιχτά", doubts):
            continue
        reads = [w["days"][day] for w in weeks if day in w["days"]]
        days[day] = {"date": reads[0]["date"]}
        for name, label in (("lunch", "μεσημέρι"), ("dinner", "βράδυ")):
            meals, where = [r[name] for r in reads], f"{day} {label}"
            meal = {}
            for key in ("firstMeal", "mainMeals", "sideDishes", "salads", "dessert"):
                values = [m[key] for m in meals]
                if isinstance(values[0], list):
                    size = vote([len(v) for v in values], f"{where} πλήθος {key}", doubts)
                    values = [v for v in values if len(v) == size]
                    meal[key] = [vote([v[i] for v in values], where, doubts) for i in range(size)]
                else:
                    meal[key] = vote(values, where, doubts)
            days[day][name] = meal
    return {"weekRange": week_range, "days": days}


def read_week(image, mime, api_key, today):
    """Διαβάζει την εικόνα δύο φορές, και τρίτη αν οι δύο διαφέρουν.

    Επιστρέφει (εβδομάδα ή None αν δεν είναι μενού, αν έγινε διπλός έλεγχος).
    """
    reads, last = [], None
    for _ in range(5):
        if len(reads) == 3 or (len(reads) == 2 and same_week(reads[0][1], reads[1][1])):
            break
        try:
            data, model = read_image(image, mime, api_key)
        except MenuError as err:  # π.χ. τέλος χρόνου: κράτα όσες αναγνώσεις έγιναν
            last = err
            break
        try:
            week = build_week(data, today) if data.get("isMenu") else None
        except MenuError as err:
            print(f"  {model}: απορρίφθηκε, {err}")
            last = err
            continue
        print(f"  Ανάγνωση {len(reads) + 1}: {model}")
        reads.append((RANK.index(model), week))
    if not reads:
        raise last
    reads.sort(key=lambda item: item[0])
    weeks = [week for _, week in reads if week]
    if len(weeks) * 2 < len(reads) or not weeks:
        return None, len(reads) > 1
    doubts = []
    result = combine(weeks, doubts)
    for doubt in doubts:
        print(f"::warning::{result['weekRange']}, δες το με το μάτι: {doubt}")
    return result, len(weeks) > 1


def same_week(a, b):
    doubts = []
    if a is None or b is None:
        return a is b
    combine([a, b], doubts)
    return not doubts


def respell(week):
    """Διορθώνει την ορθογραφία και σε εβδομάδες που είναι ήδη στο αρχείο."""
    for info in week["days"].values():
        for name in ("lunch", "dinner"):
            info[name] = {
                key: [fix_spelling(v) for v in value] if isinstance(value, list) else fix_spelling(value)
                for key, value in info[name].items()
            }
    return week


def week_dates(week):
    start, end = week["weekRange"].split(" - ")
    return parse_date(start), parse_date(end)


def merge(old, new, today):
    weeks = {w["weekRange"]: w for w in old}
    weeks.update({w["weekRange"]: w for w in new})
    ordered = sorted(weeks.values(), key=week_dates)
    recent = [w for w in ordered if week_dates(w)[1] >= today - timedelta(days=KEEP_DAYS)]
    return recent or ordered[-1:]


def save(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def main():
    api_key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not api_key:
        print("::error::Λείπει το GEMINI_API_KEY (Settings > Secrets and variables > Actions)")
        return 1

    today = date.today()
    done = json.loads(STATE_FILE.read_text("utf-8")) if STATE_FILE.exists() else []
    errors, images, new_weeks = [], [], []

    try:
        urls = find_image_urls(http(PAGE_URL).decode("utf-8", "replace"))
        if not urls:
            errors.append("Δεν βρέθηκαν εικόνες στη σελίδα. Μάλλον άλλαξε η δομή της.")
        for url in urls:
            images.append((url, Path(url).suffix.lower(), http(url)))
    except OSError as err:
        errors.append(f"Δεν άνοιξε η σελίδα του μενού: {err}")

    # Τελευταίες, ώστε η δική σου εικόνα να υπερισχύει για την ίδια εβδομάδα
    for path in sorted(MANUAL_DIR.glob("*")):
        if path.suffix.lower() in MIME:
            images.append((path.name, path.suffix.lower(), path.read_bytes()))

    for name, suffix, content in images:
        digest = hashlib.sha256(content).hexdigest()
        if digest in done:
            continue
        print(f"Νέα εικόνα: {name}")
        try:
            week, verified = read_week(content, MIME[suffix], api_key, today)
            if week:
                new_weeks.append(week)
                print(f"  OK: {week['weekRange']}")
            else:
                print("  Δεν είναι μενού, αγνοείται")
            if verified:
                done.append(digest)
            else:
                print(f"::warning::{name}: διαβάστηκε μία φορά, θα επαληθευτεί στον επόμενο έλεγχο")
        except (MenuError, OSError) as err:
            errors.append(f"{name}: {err}")

    text = MENU_FILE.read_text("utf-8") if MENU_FILE.exists() else '{"weeks": []}'
    old = [respell(week) for week in json.loads(text)["weeks"]]
    if new_weeks or old != json.loads(text)["weeks"]:
        save(MENU_FILE, {"weeks": merge(old, new_weeks, today)})
    if not new_weeks and not errors:
        print("Κανένα νέο μενού.")
    save(STATE_FILE, done[-200:])
    OLD_STATE_FILE.unlink(missing_ok=True)

    for message in errors:
        print(f"::error::{message}")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
