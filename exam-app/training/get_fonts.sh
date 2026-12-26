#!/bin/bash
# Open-licensed fonts used to imitate handwriting (needs npm, and: pip install fonttools brotli)
set -e; cd "$(dirname "$0")"; mkdir -p fonts tmp
for f in aref-ruqaa playpen-sans-arabic gulzar lateef caveat rakkas mirza amiri noto-nastaliq-urdu cairo patrick-hand kalam reem-kufi scheherazade-new marhey; do
  mkdir -p tmp/$f; (cd tmp/$f; npm pack @fontsource/$f --silent >/dev/null; tar xzf ./*.tgz)
done
python3 - <<'P'
import glob
from fontTools.ttLib import TTFont
for g in glob.glob('tmp/*/package/files/*-400-normal.woff2'):
    if '-arabic-400' in g or '-latin-400' in g:
        f=TTFont(g); f.flavor=None; f.save('fonts/'+g.split('/')[-1].replace('.woff2','.ttf'))
P
rm -rf tmp
