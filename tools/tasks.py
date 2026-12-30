"""Runs every code task's solution and starter in real Python: solutions must pass, starters must fail. Also runs the ::run blocks."""
import sys,re,glob,io,contextlib,multiprocessing as mp,os
C=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../app/src/main/assets/content')
M=(1<<64)-1
def hash64(s):
    h=(-3750763034362895579)&M
    for b in str(s).encode(): h=((h^b)*1099511628211)&M
    h^=h>>33; h=h*((-49064778989728563)&M)&M; h^=h>>33; h=h*((-4265267296055464877)&M)&M; return h^(h>>33)
def go(code,tests):
    res=[]
    def check(n,g,w): res.append((n,g==w,g,w))
    env={'hash64':hash64,'check':check,'__name__':'x'}; out=io.StringIO()
    try:
        with contextlib.redirect_stdout(out): exec(code+'\n'+tests,env)
        err=None
    except BaseException as e: err=repr(e)
    return res,err,out.getvalue()
def one(chunk):
    ls=chunk.rstrip().split('\n'); i=ls[0]; sec={}; cur=None
    for l in ls[1:]:
        m=re.match(r'^\[(\w+)\]\s*(.*)$',l)
        if m and m[1] in('brief','starter','tests','solution','hint'): cur=None if m[1]=='hint' else sec.setdefault(m[1],[])
        elif cur is not None: cur.append(l)
    sec={k:'\n'.join(v) for k,v in sec.items()}; r,e,_=go(sec['solution'],sec['tests']); bad=[x for x in r if not x[1]]; s,se,_=go(sec['starter'],sec['tests']); msg=[]
    if e or bad: msg.append(f'{i}: solution fails {e} {bad}')
    if not se and all(x[1] for x in s): msg.append(f'{i}: starter passes')
    return i,len(r),msg
if __name__=='__main__':
    ch=open(C+'/tasks.txt').read().split('\n=== task '); ch[0]=ch[0].replace('=== task ','')
    with mp.Pool(3) as p: out=p.map(one,ch)
    bad=any(ms for _,_,ms in out); print(len(out),'tasks',sum(n for _,n,_ in out),'checks'); [print(m) for _,_,ms in out for m in ms]
    n=0
    for f in sorted(glob.glob(C+'/*.txt')):
        for b in re.findall(r'(?ms)^::run\n(.*?)\n::$',open(f).read()):
            n+=1; _,e,o=go(b,''); 
            if e or not o: bad=True; print(os.path.basename(f),e,b[:80])
            if '-v' in sys.argv: print('---',os.path.basename(f)); print(o)
    print(n,'run blocks')
    sys.exit(bad)
