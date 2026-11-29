# Python PORT of the Kotlin rules, used only to cross-check the predictor's math.
# It does NOT compile or run the Kotlin code.
import random
D = {'U':(0,-1),'D':(0,1),'L':(-1,0),'R':(1,0)}
OPP = {'U':'D','D':'U','L':'R','R':'L'}
RIGHT = {'U':'R','R':'D','D':'L','L':'U'}
LEFT = {v:k for k,v in RIGHT.items()}

def predict(w,h,snake,heading,food):
    idx = {p:i for i,p in enumerate(snake)}
    n = len(snake); hx,hy = snake[0]; out = {}
    for rel,dr in (('F',heading),('L',LEFT[heading]),('R',RIGHT[heading])):
        dx,dy = D[dr]
        wall = {'U':hy+1,'D':h-hy,'L':hx+1,'R':w-hx}[dr]
        cell=(hx+dx,hy+dy); d=1; seen=False; body=None
        while d < wall:
            i = idx.get(cell)
            if i is not None and i < n-d+(1 if seen else 0):
                body=d; break
            if cell==food: seen=True
            cell=(cell[0]+dx,cell[1]+dy); d+=1
        out[rel]=(wall,body)
    return out

def simulate(w,h,snake,direction,food):
    """Real rules, food not respawned. Returns (fatal_move_number, cause)."""
    s = list(snake); dx,dy = D[direction]; m = 0
    while True:
        m += 1
        nxt=(s[0][0]+dx, s[0][1]+dy)
        if not (0<=nxt[0]<w and 0<=nxt[1]<h): return m,'WALL'
        eats = nxt==food
        if nxt in s and not (nxt==s[-1] and not eats): return m,'BODY'
        s.insert(0,nxt)
        if eats: food=None
        else: s.pop()

def random_snake(w,h,rng):
    while True:
        start=(rng.randrange(w),rng.randrange(h)); s=[start]; target=rng.randint(2,40)
        while len(s)<target:
            opts=[(s[-1][0]+dx,s[-1][1]+dy) for dx,dy in D.values()]
            opts=[p for p in opts if 0<=p[0]<w and 0<=p[1]<h and p not in s]
            if not opts: break
            s.append(rng.choice(opts))
        if len(s)>=2: return s

rng=random.Random(12345); checked=0; bad=0
for _ in range(200000):
    w,h=rng.randint(6,14),rng.randint(6,14)
    snake=random_snake(w,h,rng)
    snake=[p for p in snake]            # head first
    hd=[k for k,(dx,dy) in D.items() if (snake[0][0]-snake[1][0],snake[0][1]-snake[1][1])==(dx,dy)][0]
    free=[(x,y) for x in range(w) for y in range(h) if (x,y) not in snake]
    food=rng.choice(free) if free and rng.random()<0.8 else None
    pred=predict(w,h,snake,hd,food)
    for rel,dr in (('F',hd),('L',LEFT[hd]),('R',RIGHT[hd])):
        wall,body=pred[rel]
        m,cause=simulate(w,h,snake,dr,food)
        exp=(body,'BODY') if body is not None else (wall,'WALL')
        checked+=1
        if (m,cause)!=exp:
            bad+=1
            if bad<=5: print('MISMATCH',w,h,snake,hd,food,rel,'sim',(m,cause),'pred',exp)
print('checked',checked,'mismatches',bad)
