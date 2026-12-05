"""Rebuild bundled Unicode 15.1 emoji from the upstream test file. No network at runtime."""
from pathlib import Path
import re

root = Path(__file__).resolve().parents[1]
groups = {"Smileys & Emotion": 1, "People & Body": 2, "Component": 3, "Animals & Nature": 4, "Food & Drink": 5, "Travel & Places": 6, "Activities": 7, "Objects": 8, "Symbols": 9, "Flags": 10}
aliases = {"face": "mặt", "smiling": "cười vui", "heart": "tim yêu", "cat": "mèo", "dog": "chó", "flower": "hoa", "crying": "khóc", "angry": "giận", "coffee": "cà phê", "sun": "mặt trời nắng", "rain": "mưa", "thumbs up": "thích đồng ý", "Vietnam": "Việt Nam", "birthday": "sinh nhật", "fire": "lửa", "rice": "cơm", "money": "tiền"}
output = []
group = 1
for line in (root / "work/emoji-test.txt").read_text(encoding="utf-8").splitlines():
    if line.startswith("# group:"):
        group = groups[line.split(":",1)[1].strip()]
    match = re.match(r"^([0-9A-F ]+)\s*; fully-qualified\s*#\s*\S+\s+E[\d.]+\s+(.+)$", line)
    if match:
        glyph = "".join(chr(int(c,16)) for c in match[1].split())
        name = match[2]
        extra = " ".join(v for k,v in aliases.items() if k.lower() in name.lower())
        output.append(f"{glyph}\t{group}\t{name} {extra}")
(root / "app/src/main/assets/emoji.tsv").write_text("\n".join(output)+"\n",encoding="utf-8")
print(f"Bundled {len(output)} fully-qualified Unicode 15.1 emoji")
