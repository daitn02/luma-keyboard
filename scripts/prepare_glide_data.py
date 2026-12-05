"""Generate modified wordfreq frequency lists. Data: CC-BY-SA4.0; full upstream credits bundled separately."""
from pathlib import Path
from wordfreq import top_n_list,zipf_frequency
import urllib.request

root=Path(__file__).resolve().parents[1]
dest=root/'app/src/main/assets/glide';dest.mkdir(parents=True,exist_ok=True)
for tag in ['en','vi','ru','de','fr','es','pt','it']:
    words=top_n_list(tag,40000)
    words=[w for w in words if 2<=len(w)<=24 and w.isalpha()]
    (dest/f'{tag}.tsv').write_text(''.join(f'{w}\t{zipf_frequency(w,tag):.2f}\n' for w in words),encoding='utf-8')
    print(f'{tag}: {len(words)} entries',flush=True)
notice=urllib.request.urlopen('https://raw.githubusercontent.com/rspeer/wordfreq/master/NOTICE.md').read()
for p in [root/'docs/licenses/WORDFREQ-NOTICE.md',root/'app/src/main/assets/licenses/WORDFREQ-NOTICE.md']:p.write_bytes(notice)
license=urllib.request.urlopen('https://raw.githubusercontent.com/spdx/license-list-data/main/text/CC-BY-SA-4.0.txt').read()
for p in [root/'docs/licenses/CC-BY-SA-4.0.txt',root/'app/src/main/assets/licenses/CC-BY-SA-4.0.txt']:p.write_bytes(license)
(dest/'NOTICE.txt').write_text('Modified frequency lists generated with wordfreq3.1.1. Copyright2022 Robyn Speer. Data CC-BY-SA4.0. Credits: Google Books Ngrams, Leeds Internet Corpus, Wikipedia, ParaCrawl, OpenSubtitles, SUBTLEX authors (Marc Brysbaert et al.). Full upstream credits and license are in assets/licenses. Modification: alphabetic entries2..24 characters from top40000 and Zipf frequency; no upstream code is bundled. https://github.com/rspeer/wordfreq\n',encoding='utf-8')
