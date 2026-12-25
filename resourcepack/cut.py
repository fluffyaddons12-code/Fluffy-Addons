"""Cuts the Pawfall sheets into real 16x16 sprites: python3 cut.py <sheets folder> <out folder>"""
import sys, glob, numpy as np
from PIL import Image
from scipy import ndimage as N
src,out=sys.argv[1:3]
S={
'01':'copper iron golden diamond netherite|sword pickaxe axe shovel',
'02':'leather chainmail iron golden diamond netherite|helmet chestplate leggings boots',
'03':'bow bow_pulling_0 bow_pulling_2 crossbow_standby arrow trident/fishing_rod flint_and_steel shears compass clock shield/ender_pearl ender_eye snowball egg fire_charge firework_rocket/bucket water_bucket lava_bucket potion splash_potion totem_of_undying',
'04':'apple golden_apple enchanted_golden_apple carrot golden_carrot bread/cooked_beef cooked_porkchop cooked_chicken cookie melon_slice cooked_salmon/coal iron_ingot copper_ingot gold_ingot diamond emerald/redstone lapis_lazuli amethyst_shard quartz netherite_ingot nether_star',
'05':'#stone cobblestone stone_bricks deepslate_bricks obsidian end_stone/coal_ore iron_ore copper_ore gold_ore diamond_ore emerald_ore/redstone_ore lapis_ore netherrack nether_quartz_ore ancient lava/iron_block gold_block diamond_block emerald_block redstone_block lapis_block',
'06':'#grass_block_side grass_block_top dirt sand gravel ice/oak_planks spruce_planks birch_log oak_log oak_log_top oak_leaves/white_wool red_wool blue_wool yellow_wool lime_wool purple_wool/glass crafting_table_front furnace_front_on bookshelf tnt_side chest_front',
'10':'poplar_log# poplar_log_top# stripped_poplar_log# poplar_planks# poplar_door# bench/red_leaves# orange_leaves# yellow_leaves# red_shrub shelf_mushroom# poplar_sapling/red_cushion orange_cushion yellow_cushion green_cushion blue_cushion purple_cushion/straw_bed poplar_boat poplar_sign treasure_map forest_map leaves3',
'11':'wooden_spear stone_spear iron_spear golden_spear diamond_spear netherite_spear/copper_helmet copper_chestplate copper_leggings copper_boots copper_lantern copper_golem/mace wind_charge breeze_rod elytra purple_bundle blue_harness/sulfur# cinnabar# resin_bricks# trial_spawner nautilus_shell brush',
'08':'sun full_moon crescent fire soul_fire splash/paw crit spiral heart smoke bubble',
}
def names(k):
    v=S[k]
    if '|' in v:
        a,b=v.split('|'); return [[f'{m}_{t}' for m in a.split()] for t in b.split()],False
    blk=v[0]=='#'; return [r.split() for r in v.lstrip('#').split('/')],blk
def fit(c,n,ax,slack):
    """Best start and end for n cells along an axis: least colour change inside the cells."""
    L=c.shape[ax]; d=np.abs(np.diff(c,axis=ax)).sum(2).mean(1-ax); d=np.r_[d,0]
    best=None
    for s in range(-slack,slack+1):
        for e in range(L-slack,L+slack+1):
            k=np.round(s+(e-s)*np.arange(1,n)/n).astype(int)-1; k=k[(k>=0)&(k<L)]
            sc=sum(d[np.clip(k+o,0,L-1)].mean()*w for o,w in((0,1),(1,.5),(-1,.5)))
            if best is None or sc>best[0]: best=(sc,s,e)
    return best[1:]
def cut(a,box,n,bg):
    x0,y0,x1,y1=box; c=a[y0:y1,x0:x1].astype(float); nx,ny=n
    sx,ex=fit(c,nx,1,5); sy,ey=fit(c,ny,0,5)
    im=np.zeros((ny,nx,4),np.uint8)
    for j in range(ny):
        for i in range(nx):
            l=x0+sx+(ex-sx)*i/nx; r=x0+sx+(ex-sx)*(i+1)/nx; t=y0+sy+(ey-sy)*j/ny; b=y0+sy+(ey-sy)*(j+1)/ny
            q=(r-l)*.2; p=a[max(0,int(t+q)):int(b-q)+1,max(0,int(l+q)):int(r-q)+1].reshape(-1,3).astype(int)
            if bg is not None:
                far=np.abs(p-bg).sum(1)>24
                if far.mean()<.5: continue
                p=p[far]
            # the most common colour, not a blend
            u,inv,ct=np.unique(p//20,axis=0,return_inverse=True,return_counts=True); inv=inv.ravel()
            im[j,i]=[*np.median(p[inv==ct.argmax()],0),255]
    return im
def flat(im):
    """Takes the sheet's corner-to-corner light off, so the block tiles evenly."""
    f=im[...,:3].astype(float); y,x=np.mgrid[:16,:16]; A=np.c_[x.ravel(),y.ravel(),np.ones(256)]
    for ch in range(3):
        k=np.linalg.lstsq(A,f[...,ch].ravel(),rcond=None)[0]; f[...,ch]-=(k[0]*(x-7.5)+k[1]*(y-7.5))
    # the sheet lights each block's rim; bring the outer rows and columns level with their neighbours
    for ax in (0,1):
        g=f if ax==0 else f.transpose(1,0,2)
        for i,j in ((0,1),(15,14)): g[i]+=g[j:j+1].mean(1)-g[i:i+1].mean(1)
    im[...,:3]=f.clip(0,255); return im
def closed(im):
    """Fills see-through cells inside the outline, where a dark sprite was taken for background."""
    h,w=im.shape[:2]; l,_=N.label(np.pad(im[...,3]==0,1,constant_values=True)); hole=(l!=l[0,0])&(l>0); hole=hole[1:-1,1:-1]
    dist,(yy,xx)=N.distance_transform_edt(hole|(im[...,:3].sum(2)<90),return_indices=True)
    im[hole]=im[yy[hole],xx[hole]]; return im
def paw(q):
    """The print on a chestplate, redrawn evenly: the sheet's is wider than 16 pixels can hold."""
    px=q.load(); area=[(x,y) for y in range(5,12) for x in range(5,11)]
    seen=[px[x,y] for x,y in area if sum(px[x,y][:3])>75]; seen.sort(key=lambda c:sum(c[:3])); dark=seen[len(seen)//12]
    for x,y in area:
        if px[x,y][3] and y>5: px[x,y]=tuple((a+b)//2 for a,b in zip(px[4,y],px[11,y]))
    for x,y in ((6,6),(9,6),(5,7),(10,7),(7,8),(8,8),(6,9),(7,9),(8,9),(9,9),(6,10),(9,10)): px[x,y]=dark
    return q
KEEP={'grass_block_side','chest_front','glass','furnace_front_on','bookshelf','tnt_side','crafting_table_front','poplar_door','iron_block','gold_block','diamond_block','emerald_block','redstone_block','lapis_block'}
for k in S:
    a=np.asarray(Image.open(glob.glob(f'{src}/{k}-*.png')[0]).convert('RGB')); rows,blk=names(k)
    H=1024; W=1536
    bgc=np.median(a[4:14,8:60].reshape(-1,3),0) if k!='08' else np.median(a[960:1000,10:60].reshape(-1,3),0)
    m=np.abs(a.astype(int)-bgc).sum(2)>30
    ys0={'08':[(490,690),(735,945)]}.get(k)
    if k=='06': ys=[(38,268),(284,508),(523,736),(752,986)]
    elif ys0: ys=ys0
    else:
        p=N.binary_closing(m.sum(1)>6,iterations=5); l,_=N.label(p); ys=[(s[0].start,s[0].stop) for s in N.find_objects(l) if s[0].stop-s[0].start>60]
    if len(ys)!=len(rows):
        print(k,'rows?',ys)
        ys=[(round(28+i*(H-56)/len(rows)),round(28+(i+1)*(H-56)/len(rows))) for i in range(len(rows))]
    for r,(t,b) in zip(rows,ys):
        cw=(W-30)/len(r) if not blk else 0
        p=N.binary_closing(m[t:b].sum(0)>(2),iterations=9); l,_=N.label(p); xs=[(s[0].start,s[0].stop) for s in N.find_objects(l) if s[0].stop-s[0].start>40]
        if k=='06': xs=[(41+round(i*245.8),41+round(i*245.8)+227) for i in range(6)]
        if k=='11' and len(xs)==7: xs[3:5]=[(xs[3][0],xs[4][1])]
        if len(xs)!=len(r): print(k,r[0],len(xs),xs); continue
        for nm,(x0,x1) in zip(r,xs):
            isb=blk or nm.endswith('#'); nm=nm.rstrip('#')
            yy=np.where(m[t:b,x0:x1].sum(1)>1)[0]; y0,y1=t+yy[0],t+yy[-1]+1
            if isb:
                q=7 if k=='06' else 5 if k=='05' else 8
                im=cut(a,(x0+q,y0+q,x1-q,y1-q),(16,16),None)
                if nm=='grass_block_side': im[0]=np.roll(im[1],5,0)
                if nm not in KEEP: im=flat(im)
            else:
                g=max(x1-x0,y1-y0); n=min(16,round(g/12)) if nm!='copper_boots' else 15; u=g/n
                im=cut(a,(x0,y0,x1,y1),(max(1,min(16,round((x1-x0)/u))),max(1,min(16,round((y1-y0)/u)))),bgc)
            if nm.startswith('netherite_') or nm=='smoke': im=closed(im)
            q=Image.new('RGBA',(16,16)); z=Image.fromarray(im); q.paste(z,((16-z.width)//2,(17-z.height)//2)); (paw(q) if nm.endswith('_chestplate') else q).save(f'{out}/{nm}.png')
