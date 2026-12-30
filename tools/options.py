#!/usr/bin/env python3
"""Can a question be answered by looking at its shape? Lists questions whose right option stands out by length.
Usage: tools/options.py [ratio]   (default 1.35 times the longest wrong option)
       tools/options.py --split   moves the second sentence of a long right option into its explanation"""
import re, glob, sys
R = re.compile(r'(^::ask[^\n]*\n)(.*?)(^::$)', re.S | re.M); files = sorted(glob.glob('app/src/main/assets/content/[spciv]*[0-9].txt'))
def parts(l): a, b = l[2:].split('::', 1); return a.strip(), b.strip()
def stats(body):
    o = [l for l in body.split('\n') if l[:2] in ('+ ', '- ')]; r = [len(parts(l)[0]) for l in o if l[0] == '+']; w = [len(parts(l)[0]) for l in o if l[0] == '-']
    return (max(r) / max(w) if w and r else 1), o
if sys.argv[1:] == ['--split']:
    n = 0
    for f in files:
        def g(m):
            global n; ratio, o = stats(m[2]); body = m[2]
            wrong = max((len(parts(l)[0]) for l in o if l[0] == '-'), default=0)
            for l in o:
                t, why = parts(l)
                if l[0] != '+' or len(t) <= wrong * 1.15: continue
                s = re.split(r'(?<=[.!?;]) +|(?<=:) +(?=[a-z])', t)
                if len(s) < 2: continue
                k = 1
                while k < len(s) and len(' '.join(s[:k])) < 14: k += 1
                head, tail = ' '.join(s[:k]).rstrip(';:'), ' '.join(s[k:])
                if not tail or head.count('(') != head.count(')') or head.count('`') % 2 or head.count('**') % 2 or head.count('“') != head.count('”') or re.match(r'(Yes|No|Neither|Both)[.,]?$', head): continue
                tail = tail[0].upper() + tail[1:]; tail += '' if tail[-1] in '.!?”' else '.'
                body = body.replace(l, f'+ {head.rstrip(".") if head[-1] == "." else head} :: {tail} {why}'); n += 1
            return m[1] + body + m[3]
        s = open(f).read(); t = R.sub(g, s)
        if t != s: open(f, 'w').write(t)
    print(n, 'split')
lim = float(sys.argv[1]) if len(sys.argv) > 1 and sys.argv[1][0].isdigit() else 1.35; bad = []; total = 0; longest = 0
for f in files:
    for m in R.finditer(open(f).read()):
        ratio, o = stats(m[2]); total += 1; longest += ratio > 1.0
        if ratio > lim: bad.append((f[-7:-4], ratio, m[2].strip()))
print(f'{total} questions, right option longest in {longest}, more than {lim} times in {len(bad)}')
if '-v' in sys.argv:
    for b in bad: print(f'\n## {b[0]} {b[1]:.1f}\n' + '\n'.join(l for l in b[2].split('\n')))
