#!/bin/sh
# Runs UI tests and prints one line for each: tools/ui.sh '*FlowTest.aMission*' ...
cd "$(dirname "$0")/.." || exit 1; rm -f app/build/test-results/testDebugUnitTest/*.xml; t=; for x in "$@"; do t="$t --tests $x"; done
timeout ${T:-400} ./gradlew --offline -q :app:testDebugUnitTest $t > build/ui.log 2>&1; grep -E '^e: ' build/ui.log
python3 - <<'P'
import glob,re,html
for f in glob.glob('app/build/test-results/testDebugUnitTest/*.xml'):
    s=open(f).read()
    for m in re.finditer(r'<testcase name="(\w+)"[^>]*time="([\d.]+)"(?:/>|>(.*?)</testcase>)',s,re.S):
        t=html.unescape(m[3] or ''); print(m[1],m[2]+' s','OK' if '<failure' not in t else t[t.find('message="')+9:][:400].strip(),re.findall(r'\w+Test\.kt:\d+',t)[:4])
    o=re.search(r'<system-out><!\[CDATA\[(.*?)\]\]>',s,re.S)
    if o and o[1].strip(): print('out:',o[1].strip()[:1500])
P
