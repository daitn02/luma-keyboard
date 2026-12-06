"""Rebuild bundled Unicode 15.1 emoji and their search words. No network at runtime.

Inputs (kept in gitignored work/):
  work/emoji-test.txt                       Unicode emoji-test.txt 15.1
  work/cldr/{en,vi}.xml                     CLDR release-45 common/annotations
  work/cldr/derived-{en,vi}.xml             CLDR release-45 common/annotationsDerived (skin tones etc.)
Output app/src/main/assets/emoji.tsv, one emoji per line:
  glyph \t group \t names (English + Vietnamese CLDR names) \t keywords (CLDR) \t curated "rank words · rank words" (rank = position for those words; "a+b" is a phrase whose words alone count less)
"""
from pathlib import Path
import html
import re

root = Path(__file__).resolve().parents[1]
groups = {"Smileys & Emotion": 1, "People & Body": 2, "Component": 3, "Animals & Nature": 4, "Food & Drink": 5, "Travel & Places": 6, "Activities": 7, "Objects": 8, "Symbols": 9, "Flags": 10}

# Everyday Vietnamese/English chat words that CLDR does not cover. Glyph order = rank order for that word.
curated = [
    ("tim tym thả+tim yêu love iu thương", "❤️ 🥰 😍 💕 💖 💗 😘 💓 💞 💘 💝 ♥️ 🫶"),
    ("haha hihi hehe kkk keke lol lmao cười vui happy", "😂 🤣 😆 😁 😄 😅 😹 😀 😊"),
    ("khóc huhu hic buồn sad cry", "😭 😢 🥲 😿 😞 😔 💔 🥺 😥"),
    ("buồn chán sầu thất+vọng", "😔 😞 😟 🙁 ☹️ 😕"),
    ("ok oke okela okie được ừ ừm đồng ý yes", "👌 👍 ✅ 🆗 🙆"),
    ("like thích đỉnh good", "👍 ❤️ 👌 💯 🔥"),
    ("cảm+ơn cám+ơn thanks thank+you tks", "🙏 🥰 ❤️ 😊 💐"),
    ("xin+lỗi sorry", "🙏 😔 🥺 😞"),
    ("năn+nỉ xin+xin+đi please mắt+cún", "🥺 🙏 🥹"),
    ("chúc+mừng mừng congrats congratulations", "🎉 🥳 🎊 👏 🍾 🏆"),
    ("sinh+nhật hpbd happy+birthday sn", "🎂 🥳 🎉 🎁 🎈 🍰 🕯️"),
    ("ngủ buồn+ngủ ngủ+ngon good+night gn", "😴 💤 🌙 😪 🛌 🥱"),
    ("chào hi hello bye tạm+biệt vẫy", "👋 🤗 😊"),
    ("giận tức cáu bực điên angry", "😡 😠 🤬 😤 👿 💢"),
    ("sợ hãi hoảng scared", "😱 😨 😰 😧 🫣"),
    ("ngại xấu+hổ mắc+cỡ ngượng shy", "😳 🙈 ☺️ 🫣 😊"),
    ("hôn thơm chụt kiss", "😘 😗 😚 😙 💋 😽"),
    ("ôm hug", "🤗 🫂"),
    ("vỗ+tay clap", "👏 🙌"),
    ("cố+lên fighting mạnh khỏe gym tập", "💪 ✊ 🔥 🏋️"),
    ("nóng hot", "🥵 🔥 ☀️"),
    ("lạnh rét cold", "🥶 ❄️ ☃️"),
    ("tiền giàu money", "💰 💵 🤑 💸 💲"),
    ("mệt mỏi đuối tired", "😩 😫 🥱 😮‍💨 😪"),
    ("đói thèm ngon", "🤤 😋 🍜 🍚"),
    ("ăn cơm ăn+cơm+chưa", "🍚 🍜 🍽️ 🥢 🍱"),
    ("phở bún mì", "🍜 🍝"),
    ("bánh+mì", "🥖 🥪"),
    ("cà+phê cafe cf coffee", "☕"),
    ("trà+sữa", "🧋"),
    ("bia nhậu dô zô cheers", "🍻 🍺 🥂"),
    ("rượu", "🍷 🍶 🥃"),
    ("chó cún", "🐶 🐕 🐩"),
    ("mèo", "🐱 🐈 😺"),
    ("heo lợn", "🐷 🐖 🐽"),
    ("gà", "🐔 🐓 🐤 🍗"),
    ("bò", "🐄 🐮 🐂"),
    ("trâu", "🐃"),
    ("tết năm+mới lì+xì", "🧧 🎆 🎇 🌸 🏮"),
    ("hoa+mai", "🌼"),
    ("hoa+đào", "🌸"),
    ("việt+nam vn", "🇻🇳"),
    ("đẹp xinh dễ+thương cute", "😍 🥰 ✨ 💅 🥹"),
    ("ngầu cool", "😎 🆒"),
    ("suy+nghĩ hmm nghĩ", "🤔 🧐"),
    ("bó+tay facepalm", "🤦 🤦‍♂️ 🤦‍♀️"),
    ("kệ nhún+vai chịu", "🤷 🤷‍♂️ 🤷‍♀️"),
    ("toang xỉu chết dead", "💀 😵 🫠 😵‍💫 ☠️"),
    ("xịn đỉnh chất 100", "🔥 💯 👑 🤩"),
    ("học sách", "📚 ✏️ 🎓 📖"),
    ("làm+việc work", "💻 💼 🧑‍💻"),
    ("lấp+lánh sparkle", "✨ 🌟"),
    ("thất+tình", "💔 😭"),
    ("nhìn xem", "👀 👁️"),
    ("cầu+nguyện pray", "🙏"),
    ("mưa", "🌧️ ☔ 🌦️"),
    ("nắng", "☀️ 🌞 😎"),
]

def norm_cp(s: str) -> str:
    return s.replace("️", "")

def read_cldr(path: Path) -> dict:
    data = {}
    for match in re.finditer(r'<annotation cp="([^"]+)"( type="tts")?>([^<]*)</annotation>', path.read_text(encoding="utf-8")):
        cp, tts, text = norm_cp(html.unescape(match[1])), match[2], html.unescape(match[3])
        entry = data.setdefault(cp, {"name": "", "keywords": []})
        if tts: entry["name"] = text
        else: entry["keywords"] = [k.strip() for k in text.split("|") if k.strip()]
    return data

cldr = {}
for lang in ("en", "vi"):
    merged = read_cldr(root / f"work/cldr/{lang}.xml")
    for cp, value in read_cldr(root / f"work/cldr/derived-{lang}.xml").items():
        merged.setdefault(cp, value)
    cldr[lang] = merged

extra = {}
for words, glyphs in curated:
    for rank, glyph in enumerate(glyphs.split()):
        extra.setdefault(norm_cp(glyph), []).append(f"{rank} {words}")

def unique_words(parts, skip):
    seen, out = set(skip), []
    for part in parts:
        for word in part.lower().split():
            if word not in seen:
                seen.add(word); out.append(word)
    return " ".join(out)

skin = re.compile("[\U0001F3FB-\U0001F3FF]")
output, found = [], set()
group = 1
for line in (root / "work/emoji-test.txt").read_text(encoding="utf-8").splitlines():
    if line.startswith("# group:"):
        group = groups[line.split(":",1)[1].strip()]
    match = re.match(r"^([0-9A-F ]+)\s*; fully-qualified\s*#\s*\S+\s+E[\d.]+\s+(.+)$", line)
    if not match: continue
    glyph = "".join(chr(int(c,16)) for c in match[1].split())
    key = norm_cp(glyph)
    name = match[2]
    vi = cldr["vi"].get(key, {})
    en = cldr["en"].get(key, {})
    names = name.lower()
    if vi.get("name"): names += " · " + vi["name"].lower()
    toned = skin.search(glyph) is not None
    # Skin-tone variants only keep their names: search shows the base emoji, like iOS.
    keywords = "" if toned else unique_words(en.get("keywords", []) + vi.get("keywords", []), names.replace("·", " ").split())
    words = " · ".join(extra.get(key, []))
    if words: found.add(key)
    output.append(f"{glyph}\t{group}\t{names}\t{keywords}\t{words}")
missing = set(extra) - found
if missing: raise SystemExit(f"curated glyphs not in emoji-test.txt: {' '.join(sorted(missing))}")
(root / "app/src/main/assets/emoji.tsv").write_text("\n".join(output)+"\n",encoding="utf-8")
print(f"Bundled {len(output)} fully-qualified Unicode 15.1 emoji with CLDR en/vi words and {len(extra)} curated entries")
