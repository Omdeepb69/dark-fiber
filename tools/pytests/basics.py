import math, heapq, bisect
from collections import defaultdict, deque, Counter, OrderedDict
import itertools, functools
print(7//2, -7//2, 7%3, -7%3, 2**100, 2**-1, 7/2, 10**20//3, -5.5//2, 5.5%-2)
print(0.1+0.2, 1e16, 1e-5, 100.0, 1.5e300, 3.0, -0.0, 123456789.123)
print(f"{3.14159:.2f} {1234567:,} {0.256:.1%} {'ab':>5}|{'ab':<5}|{'ab':^5}| {42:05d} {255:x} {5:b} {1e6:.0f} {12345.678:,.1f} {0.00001234:.3g} {1234567:.3g}")
x=5; print(f"{x=} {x!r} {'q'!r} {{}} {x+1:>{x}}")
a=[1,2,3,4,5]; print(a[::-1], a[1:4], a[-2:], a[::2], a[4:1:-1]); a[1:3]=[9,9,9]; print(a); del a[0]; print(a)
print([i*j for i in range(3) for j in range(3) if i!=j], {k:v for k,v in zip('abc',range(3))}, {x%3 for x in range(9)})
print(sorted([3,1,2],reverse=True), sorted(['bb','a','ccc'],key=len), sorted([(2,'b'),(1,'z'),(2,'a')]))
d={'a':1}; d['b']=2; print(d, d.get('z',0), list(d.items()), 'a' in d, d.pop('a'), d.setdefault('q',[]), d)
s={3,1}; s.add(2); print(len(s), 2 in s, s|{7}, s&{1}, s-{1})
print("a,b,c".split(','), ' x y '.split(), '-'.join(['a','b']), 'abc'.upper(), 'hello'.replace('l','L'), 'abc'.find('c'), 'x'*3)
def f(a,b=2,*args,c=3,**kw): return (a,b,args,c,kw)
print(f(1), f(1,5,6,7,c=9,z=1), f(*[1,2],**{'c':4}))
def counter():
    n=0
    def inc():
        nonlocal n
        n+=1
        return n
    return inc
c=counter(); c(); print(c())
class A:
    k=1
    def __init__(self,v): self.v=v
    def get(self): return self.v
    @property
    def dbl(self): return self.v*2
    @staticmethod
    def st(x): return x+1
    @classmethod
    def mk(cls): return cls(7)
    def __repr__(self): return f"A({self.v})"
    def __eq__(self,o): return self.v==o.v
    def __lt__(self,o): return self.v<o.v
    def __hash__(self): return hash(self.v)
class B(A):
    def __init__(self,v): super().__init__(v+1); self.w=0
    def get(self): return super().get()*10
b=B(4); print(b.get(), b.dbl, A.st(1), A.mk(), b, sorted([A(3),A(1)]), A(1)==A(1), {A(1):5}[A(1)], isinstance(b,A), type(b).__name__)
try:
    {}['zz']
except KeyError as e: print('KeyError', e)
try: raise ValueError("bad")
except (TypeError,ValueError) as e: print(type(e).__name__, e)
finally: print('fin')
class MyErr(Exception):
    pass
try:
    try: raise MyErr("inner")
    except MyErr: raise
except Exception as e: print(repr(e))
def gen(n):
    for i in range(n):
        yield i*i
print(list(gen(4)), sum(gen(5)), max(gen(3)))
h=[]; 
for v in [5,2,8,1]: heapq.heappush(h,v)
print(heapq.heappop(h), heapq.heappop(h), h, heapq.nlargest(2,[1,5,3]))
print(bisect.bisect_left([1,3,5],3), bisect.bisect_right([1,3,5],3), bisect.bisect([1,3,5],9))
dd=defaultdict(list); dd['x'].append(1); print(dict(dd), Counter('aab').most_common(1), len(Counter([1,1])))
q=deque([1,2,3],maxlen=3); q.append(4); q.appendleft(0); print(q, q.popleft(), len(q))
o=OrderedDict(); o['a']=1; o['b']=2; o.move_to_end('a'); print(list(o), o.popitem(last=False))
i=0
while True:
    i+=1
    if i==3: continue
    if i>5: break
else: print('no')
for z in range(2): pass
else: print('for-else', z)
print(any([0,1]), all([]), min(3,1,2), max([1,5],key=lambda v:-v), abs(-3), round(2.5), round(2.675,2), divmod(7,3), int('12'), int(3.9), float('1.5'))
print(math.ceil(2.1), math.floor(-2.1), math.log2(8), math.sqrt(16), math.inf, math.gcd(12,18), math.comb(5,2))
first,*rest=[1,2,3]; print(first,rest); (p,q2),r=(1,2),3; print(p,q2,r)
print(1<2<3, 1<3<2, not True, None is None, [] or 'x', 0 and 1, 'yes' if a else 'no')
print(list(itertools.product([1,2],[3])), list(itertools.combinations([1,2,3],2)), functools.reduce(lambda a,b:a*b,[1,2,3,4]), list(itertools.accumulate([1,2,3])))
print(0xff, 0b101, 1_000, 6&3, 6|3, 6^3, ~5, 1<<10, -8>>1, (1<<64)-1 & 0xffffffff)
print("%d of %s %.2f" % (3,'x',2.5), "{} {:.1f} {n}".format(1,2.25,n=4), [1,[2,'a']], (1,), None, True, "it's")
print([1,2]==[1,2], (1,2)<(1,3), "a"<"b", 1==1.0, [1]+[2], [0]*3, (1,)*2, 'b' in 'abc')
if (n:=10)>5: print(n)
m=[[0]*2 for _ in range(2)]; m[0][1]=5; print(m); x=y=3; print(x,y); x,y=y+1,x; print(x,y)
print(list(map(lambda t:t+1,[1,2])), list(filter(None,[0,1,2])), list(reversed([1,2])), list(enumerate('ab',1)))
print(str(1.0), repr('a\n'), str([1.5,'x']), len("héllo"), ord('a'), chr(98), hex(255), bin(5))
assert 1+1==2, "math"
print(9223372036854775807+1, -9223372036854775808-1, 3037000500*3037000500, 4611686018427387904*2, 4611686018427387904*3, -4611686018427387904*2, 123456789012*987654321098)
