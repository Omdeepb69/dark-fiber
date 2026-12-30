"""Kotlin reads `fun f() = expr; next` as one broken statement. Put a newline after such local functions."""
import re,sys
for p in sys.argv[1:]:
    s=open(p).read(); out=[]; i=0; n=0
    for m in re.finditer(r'(?m)(?:(?<=[;{>] )|^ +)fun [\w.<>?]+\(',s):
        j=m.end(); d=1
        while d: d+={'(':1,')':-1}.get(s[j],0); j+=1
        k=s.find('=',j); b=s.find('{',j)
        if k<0 or (b>=0 and b<k) or '\n' in s[j:k]: continue
        q=k+1; d=0; st=None
        while True:
            c=s[q]
            if st:
                if c=='\\': q+=1
                elif c==st: st=None
            elif c in '"': st=c
            elif c in '([{': d+=1
            elif c in ')]}':
                d-=1
                if d<0: break
            elif c==';' and d==0: break
            elif c=='\n' and d==0: break
            q+=1
        if s[q]==';': out.append((i,q)); i=q+1; n+=1
    r=''.join(s[a:b]+'\n   ' for a,b in out)+s[i:]
    if n: open(p,'w').write(r); print(p,n)
