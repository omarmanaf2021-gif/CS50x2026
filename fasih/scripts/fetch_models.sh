#!/bin/bash
# ينزّل نماذج الأصوات ومكتبة النطق (كبيرة على git). التشغيل: pip install onnx numpy && scripts/fetch_models.sh
set -euo pipefail; cd "$(dirname "$0")/.."; A=app/src/main/assets; U=https://github.com/k2-fsa/sherpa-onnx/releases/download; T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
mkdir -p app/libs $A/kareem/espeak-ng-data/lang/sem $A/multi
curl -fsSL -o app/libs/sherpa-onnx.aar $U/v1.13.4/sherpa-onnx-static-link-onnxruntime-1.13.4.aar &
curl -fsSL $U/tts-models/vits-piper-ar_JO-kareem-medium.tar.bz2 | tar xj -C "$T" &
curl -fsSL $U/tts-models/sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2 | tar xj -C "$T" & wait
K=$T/vits-piper-ar_JO-kareem-medium; python3 scripts/shrink_voice.py $K/*.onnx $A/kareem/kareem.onnx; cp $K/tokens.txt $A/kareem/
(cd $K/espeak-ng-data; cp phondata phonindex phontab intonations ar_dict en_dict "$OLDPWD/$A/kareem/espeak-ng-data/"; cp lang/sem/ar "$OLDPWD/$A/kareem/espeak-ng-data/lang/sem/"; mkdir -p "$OLDPWD/$A/kareem/espeak-ng-data/lang/gmw"; cp lang/gmw/en "$OLDPWD/$A/kareem/espeak-ng-data/lang/gmw/")
cp "$T"/sherpa-onnx-supertonic*/{*.onnx,tts.json,*.bin,LICENSE} $A/multi/
