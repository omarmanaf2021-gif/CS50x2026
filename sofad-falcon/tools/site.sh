#!/bin/bash
# يجهّز مجلد الموقع: tools/site.sh <مجلد-جديد>
set -e
R=$(cd "$(dirname "$0")/.." && pwd); O=${1:?folder}; [ -e "$O" ] && { echo "المجلد موجود: $O"; exit 1; }
mkdir -p "$O/public"; cp -r "$R/app/src/main/assets/www/." "$O/public/"; cp "$R/release/sofad-falcon.apk" "$O/public/"
cd "$O/public"
F=$(find . -type f ! -name '*.apk' ! -name '*.txt' ! -name sw.js ! -path './classic/*' | sed 's#^\./##' | sort | sed "s/.*/'&'/" | paste -sd,)
V=$(find . -type f ! -name '*.apk' -exec sha256sum {} + | sort | sha256sum | cut -c1-12)
sed -i "s#const VER = 'dev', FILES = \[\];#const VER = 'sofad-$V', FILES = ['./',$F];#" sw.js
cat > ../netlify.toml <<'T'
[build]
  publish = "public"
  command = ""
[[headers]]
  for = "/*.apk"
  [headers.values]
    Content-Type = "application/vnd.android.package-archive"
[[headers]]
  for = "/*"
  [headers.values]
    X-Content-Type-Options = "nosniff"
    Referrer-Policy = "no-referrer"
    Cache-Control = "public, max-age=0, must-revalidate"
T
echo "sofad-$V"
