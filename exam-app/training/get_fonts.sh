#!/bin/bash
# Open-licensed fonts used to imitate handwriting (needs npm, and: pip install fonttools brotli)
set -e; cd "$(dirname "$0")"; mkdir -p fonts tmp
for f in aref-ruqaa playpen-sans-arabic gulzar lateef caveat rakkas mirza amiri noto-nastaliq-urdu cairo patrick-hand kalam reem-kufi scheherazade-new marhey \
  aref-ruqaa-ink lemonada harmattan katibeh jomhuria vibes el-messiri lalezar mada tajawal almarai changa markazi-text ruwudu badeen-display alkalami noto-naskh-arabic \
  noto-sans-arabic baloo-bhaijaan-2 alexandria readex-pro zain gveret-levin shantell-sans indie-flower gochi-hand handlee neucha architects-daughter; do
  mkdir -p tmp/$f; (cd tmp/$f; npm pack @fontsource/$f --silent >/dev/null; tar xzf ./*.tgz)
done
python3 - <<'P'
import glob
from fontTools.ttLib import TTFont
for g in glob.glob('tmp/*/package/files/*-normal.woff2'):
    if any(k in g for k in ('-arabic-400','-arabic-700','-latin-400')):
        f=TTFont(g); f.flavor=None; f.save('fonts/'+g.split('/')[-1].replace('.woff2','.ttf'))
P
rm -rf tmp
