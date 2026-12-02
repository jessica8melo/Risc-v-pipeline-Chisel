"""Modelo de referencia da varredura: porta fiel do gerador (java.util.Random, semente 42)
e do RefCache dos testes. Reproduz exatamente a Tabela 4.8/4.9 do trace antigo (validado)."""
import sys
class JRandom:
    M=(1<<48)-1
    def __init__(s,seed): s.seed=(seed ^ 0x5DEECE66D) & s.M
    def next(s,bits):
        s.seed=(s.seed*0x5DEECE66D+0xB)&s.M
        r=s.seed>>(48-bits)
        if bits==32 and r>=1<<31: r-=1<<32
        return r
    def nextInt(s,bound=None):
        if bound is None: return s.next(32)
        if bound&-bound==bound: return (bound*s.next(31))>>31
        while True:
            bits=s.next(31); val=bits%bound
            if bits-val+(bound-1) < (1<<31): return val
FOOT,HOT,WARM=24*1024,4*1024,12*1024
def gen(total,seed=42):
    rng=JRandom(seed); fw=FOOT//4; out=[]
    while len(out)<total:
        pick=rng.nextInt(100)
        region=HOT if pick<60 else (WARM if pick<85 else FOOT)
        base=rng.nextInt(region//4); burst=1+rng.nextInt(4); k=0
        while k<burst and len(out)<total:
            w=rng.nextInt(4)==0
            if w: rng.nextInt()
            out.append((((base+k)%fw)*4,w)); k+=1
    return out
class Ref:
    def __init__(s,cap,ways,line,policy):
        s.line,s.ways,s.policy=line,ways,policy; s.sets=cap//(line*ways)
        s.lines=[[None]*ways for _ in range(s.sets)]; s.rec=[[] for _ in range(s.sets)]
        s.fifo=[0]*s.sets; s.hits=s.misses=s.wb=0
    def access(s,addr,write):
        ln=addr//s.line; st=ln%s.sets; tag=ln//s.sets; w=s.lines[st]
        way=next((i for i,l in enumerate(w) if l and l[0]==tag),-1)
        if way>=0: s.hits+=1
        else:
            s.misses+=1
            inv=next((i for i,l in enumerate(w) if l is None),-1)
            way=inv if inv>=0 else (s.rec[st][-1] if s.policy=="Lru" else s.fifo[st])
            if w[way] and w[way][1]: s.wb+=1
            w[way]=[tag,False]; s.fifo[st]=(s.fifo[st]+1)%s.ways
        if way in s.rec[st]: s.rec[st].remove(way)
        s.rec[st].insert(0,way)
        if write: w[way][1]=True
def run(trace,warm,cap,ways,line,policy="Lru"):
    r=Ref(cap,ways,line,policy)
    for i,(a,wr) in enumerate(trace):
        if i==warm: r.hits=r.misses=r.wb=0
        r.access(a,wr)
    return r
def compulsory(trace,warm,line):
    seen={a//line for a,_ in trace[:warm]}; new=set()
    for a,_ in trace[warm:]:
        ln=a//line
        if ln not in seen: new.add(ln)
    return len(new)
def label(cap,ways,line,policy):
    k=cap/1024; ks=f"{int(k)}KiB" if k==int(k) else f"{k}KiB"
    return f"{ks}-{ways}way-{line}B-{policy}"
AXES=[("capacidade",k*1024,4,16,"Lru") for k in (1,2,4,8,16)]+\
     [("associatividade",8192,w,16,"Lru") for w in (1,2,4,8)]+\
     [("linha",8192,4,l,"Lru") for l in (8,16,32,64)]+\
     [("politica",8192,4,16,p) for p in ("Lru","Fifo","Random")]
def sweep(warm,meas):
    tr=gen(warm+meas); rows=[]; cache={}
    for ax,cap,w,l,p in AXES:
        key=(cap,w,l,p)
        if p=="Random": rows.append((ax,cap,w,l,p,None)); continue
        if key not in cache: cache[key]=run(tr,warm,cap,w,l,p)
        rows.append((ax,cap,w,l,p,cache[key]))
    return tr,rows
if __name__=="__main__":
    warm,meas=int(sys.argv[1]),int(sys.argv[2]); out=sys.argv[3]
    tr,rows=sweep(warm,meas)
    with open(out,"w") as f:
        f.write("eixo,config,capacidade_bytes,vias,linha_bytes,politica,acessos,hits,misses,write_backs,taxa_acerto,aquecimento\n")
        for ax,cap,w,l,p,r in rows:
            if r is None: continue   # Random: so no hardware
            f.write(f"{ax},{label(cap,w,l,p)},{cap},{w},{l},{p},{meas},{r.hits},{r.misses},{r.wb},{r.hits/meas:.4f},{warm}\n")
    print("gravado",out)
