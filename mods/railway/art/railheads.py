"""Build the compact, shared UV sheet for every piece of track in Blender."""
import sys
from math import cos, sin, pi
import numpy as np
if '--' in sys.argv and '--libraries' in sys.argv:
    sys.path.insert(0, sys.argv[sys.argv.index('--libraries')+1])
import shapely
from shapely import Polygon, box, union_all

# Physical dimensions use 32 model units per block. The two curved islands
# share a texel pitch with the straight. Rotate the bend to get its other hand.
SIZE = 512
PITCH = 7.5
LENGTH = 240
WIDTH = 23
HEIGHT = 20
BEND = (1, 1, LENGTH, LENGTH)
TURNOUT = (243, 1, LENGTH, LENGTH)
STEEL = (485, 1, WIDTH, LENGTH)
PROFILE = (1, 243, LENGTH, HEIGHT)
INCLINE = (1, 356, 124, 152)
BOARD = [(1+229*(i%2), 266+45*(i//2), 225, 41) for i in range(4)]
EDGE = [(243, 243, 225, 18), (230, 356, 225, 18)]
END_GRAIN = (460, 266, 41, 18)
CHAIR = (238, 470, 67, 31)
SHORT_CHAIR = (310, 470, 53, 23)
NARROW_CHAIR = (368, 470, 53, 10)
TOE = (425, 470, 48, 20)
# Smaller rectangular trims for the trestle, fastener edges and buffer.
WOOD, IRON, POLISHED, BRASS, RED, IVORY, STRIPES, END = range(8)
TRIMS = [(213,378,20,80), (131,378,80,36), (238,378,80,86), (324,378,64,64),
         (392,378,40,40), (436,378,16,16), (131,460,104,26), END_GRAIN]


def bend(side, inner, outer):
    angles = [i*pi/48 for i in range(25)]
    def edge(r):
        return [(side*(16-r*cos(t)),16-r*sin(t)) for t in angles]
    return Polygon(edge(inner)+edge(outer)[::-1])


def track_outline(index):
    paths = []
    ways = []
    if index == 2:
        paths.extend(box(-16,z-1.5,16,z+1.5) for z in (-9,9))
        ways.extend([box(-16,6.45,16,7.5), box(-16,-7.5,16,-6.45)])
    for side in ((-1,1) if index==2 else (2*index-1,)):
        paths.extend(bend(side,r-1.5,r+1.5) for r in (7,25))
        ways.extend((bend(side,8.5,9.55),bend(side,22.45,23.5)))
    shape = union_all(paths,grid_size=.00001)
    if index == 2:
        shape = shape.difference(union_all(ways,grid_size=.00001),grid_size=.00001)
    return shape


def walls(shape):
    # Only the vertical silhouette needs segments. No hidden walls across
    # joints, no separate steel layers or overlapping strips at the frog.
    for polygon in shapely.get_parts(shape.simplify(.105)):
        for ring in shapely.get_rings(polygon):
            corners = list(ring.coords)
            for a,b in zip(corners,corners[1:]):
                if any(abs(a[i])==16 and a[i]==b[i] for i in (0,1)):
                    continue
                yield a,b


def tread_map(index,x,z):
    # Map arc length, not world coordinates, into the forged steel grain.
    nearest = np.full(x.shape,100.)
    travel = np.zeros_like(x)
    for side in ((-1,1) if index==2 else (2*index-1,)):
        angle = np.arctan2(16-z,16-side*x)
        radius = np.hypot(16-side*x,16-z)
        for r in (7,25):
            d = abs(radius-r)
            along = 32*angle/(pi/2)
            travel = np.where(d<nearest,along,travel)
            nearest = np.minimum(d,nearest)
    if index==2:
        d = abs(abs(z)-9)
        travel = np.where(d<=nearest,x+16,travel)
        nearest = np.minimum(d,nearest)
    for edge,d in [(16-z,abs(abs(x)-9)),(16-abs(x),abs(abs(z)-9))]:
        near = edge<.2
        nearest = np.where(near,d,nearest)
        travel = np.where(near,0,travel)
    return nearest, travel


def resample(image,w,h):
    """Area sample a rectangular material island before packing its gutter."""
    def rows(src,n):
        scale = len(src)/n
        src_y = np.arange(len(src))
        out_y = np.arange(n)[:,None]*scale
        area = np.minimum(src_y+1,out_y+scale)-np.maximum(src_y,out_y)
        return np.tensordot(np.maximum(area,0)/scale,src,axes=(1,0))
    return rows(rows(image,h).swapaxes(0,1),w).swapaxes(0,1)


def steel_top(forge, distance, travel):
    # A thin, polished shoulder next to a darker rolled edge. Longitudinal
    # wear and reflected light meet at the same section at every joint.
    band = np.clip(np.rint(distance*PITCH).astype(int),0,11)
    shine = np.array([1.13,1.1,1.11,1.06,1.03,1,.95,.94,1.04,1.34,1.17,.54])
    u = np.rint(300-287*np.cos(travel*pi/16)).astype(int)
    grain = forge[130+band*4,u,:3]
    tint = np.array([.645,.647,.668])
    grain = grain/np.mean(forge[130:178,:600,:3],axis=(0,1))
    return tint*shine[band,None]*(.44+.56*grain)


def chair(iron, w, h):
    """Bake the bevel, washers and brass fasteners into the top of one plate."""
    plate = resample(iron[:h*4,:w*4],w,h)
    yy,xx = np.indices((h,w))
    edge = np.minimum.reduce([xx,yy,w-1-xx,h-1-yy])
    plate[:,:,:3] *= np.choose(np.minimum(edge,3),[.47,1.68,1.23,.86])[:,:,None]
    radius = min(5.2,h*.385)
    for x in (w*.135-.5,w*.865-.5):
        for y in ((h*.258-.5,h*.742-.5) if h>=28 else ((h-1)*.5,)):
            a,b = (xx-x)/radius,(yy-y)/radius
            d = np.maximum(abs(b),.866*abs(a)+.5*abs(b))
            plate[np.hypot(a-.08,b-.17)<1.33,:3] *= .37
            for limit,rgb in [(1.13,[.29,.15,.076]),(1,[.71,.36,.106]),
                              (.76,[.99,.70,.285]),(.54,[.85,.49,.136])]:
                plate[d<limit,:3] = rgb
            plate[(d<1)&(d>=.76)&(a+b<-.31),:3] = [1,.885,.52]
            plate[(d<.54)&(a+b<-.17),:3] = [.98,.637,.185]
    return plate


def atlas_with_treads(bpy, source, output):
    def read(path):
        image = bpy.data.images.load(str(path))
        w,h = image.size
        pixels = np.array(image.pixels[:],dtype=np.float32).reshape(h,w,4)[::-1]
        bpy.data.images.remove(image)
        return pixels
    materials = read(source)
    forge = read(source.parent/'Forge.png')
    oak = read(source.parent/'Oak.png')
    iron = forge[:627,627:]
    result = np.zeros((SIZE,SIZE,4),dtype=np.float32)
    used = np.zeros((SIZE,SIZE),dtype=bool)
    def put(rect,pixels):
        u,v,w,h = rect
        assert pixels.shape == (h,w,4), (rect,pixels.shape)
        target = np.s_[v-1:v+h+1,u-1:u+w+1]
        assert not used[target].any(), rect
        used[target] = True
        result[target] = np.pad(pixels,((1,1),(1,1),(0,0)),mode='edge')

    distance,travel = np.meshgrid(abs(np.arange(WIDTH)-11)/PITCH,np.linspace(0,32,LENGTH))
    straight = np.ones((LENGTH,WIDTH,4))
    straight[:,:,:3] = steel_top(forge,distance,travel)
    put(STEEL,straight)
    x,z = np.meshgrid(*[(np.arange(LENGTH)+.5)/PITCH-16]*2)
    for i,rect in [(0,BEND),(2,TURNOUT)]:
        tile = np.ones((LENGTH,LENGTH,4))
        tile[:,:,:3] = steel_top(forge,*tread_map(i,x,z))
        tile[:,:,3] = shapely.contains_xy(track_outline(i),x,z)
        ports = [tile[-1],tile[:,0]]
        if i==2:
            ports.append(tile[:,-1])
        for edge in ports:
            # At every port two full-width running surfaces, no color step.
            hits = np.where(edge[:,3]>.5)[0]
            assert np.array_equal(hits,np.r_[41:64,176:199]),(i,hits)
            for center in (52,187):
                np.testing.assert_array_equal(edge[center-11:center+12],straight[0])
        put(rect,tile)
    profile = resample(iron[:52],LENGTH,HEIGHT)
    profile[:,:,:3] *= np.interp(np.arange(HEIGHT),[0,1,3,6,7,9,14,16,17,19],
                                  [1.32,1.9,1.17,.82,.39,.61,.48,.9,1.41,.4])[:,None,None]
    put(PROFILE,profile)
    # Both halves of each rising web reuse one UV island. Its vertical
    # boundaries stop exactly at the join, including at a change of grade.
    w,h = INCLINE[2:]
    depth = 2.6*2**.5
    x = (np.arange(w)[None,:]+.5)*16/w
    y = (np.arange(h)[:,None]+.5)*(16+depth)/h
    rows = np.clip((y-x)*HEIGHT/depth,0,HEIGHT-1).astype(int)
    slope = profile[rows,np.arange(w)]
    slope[:,:,3] = (x<=y)&(y<=x+depth)
    put(INCLINE,slope)
    # Take each top from a single plank, preserving the worn rim. All cuts
    # follow the long axis. End faces have their own annual-ring island.
    for i,number in enumerate((2,5,4,0)):
        a,b = [round(len(oak)*n/8) for n in (number,number+1)]
        board = resample(oak[a+1:b-1,80:-80],225,41)
        board[:,:,:3] *= [1.03,1.18,1.21]
        board[:,[0,-1],:3] *= .55
        board[[0,-1],:,:3] *= .74
        put(BOARD[i],board)
        if i<2:
            edge = resample(oak[a+31:b-28,80:-80],225,18)
            edge[:,:,:3] *= [.91,1.04,1.01]
            edge[[0,-1],:,:3] *= .53
            put(EDGE[i],edge)
    for rect in (CHAIR,SHORT_CHAIR,NARROW_CHAIR,TOE):
        put(rect,chair(iron,*rect[2:]))
    for rect,pixels in zip(TRIMS,[oak[:157,120:910].swapaxes(0,1),iron[:280],forge[:627,:627],
                                   forge[627:,:627],materials[256:384,:128],
                                   materials[256:384,128:],materials[403:435,:128],
                                   forge[784:1060,627:]]):
        put(rect,resample(pixels,*rect[2:]))
    baked = bpy.data.images.new('Pandi Railway • shared UV',SIZE,SIZE,alpha=True)
    baked.filepath_raw = str(output)
    baked.file_format = 'PNG'
    baked.pixels.foreach_set(np.clip(result[::-1],0,1).ravel())
    baked.save()
    baked.pack()
    return baked


def stop_uv(bpy,atlas,output):
    """Entity textures must live under Items. Repack only the stop's islands."""
    data = np.array(atlas.pixels[:],dtype=np.float32).reshape(SIZE,SIZE,4)[::-1]
    result = np.zeros((128,128,4),dtype=np.float32)
    islands = []
    for rect,w,h,x,y in [
        (TRIMS[STRIPES],104,26,1,1), (BOARD[3],104,18,1,29),
        (TRIMS[IRON],80,33,1,49), (TRIMS[POLISHED],80,33,1,84),
        (TRIMS[WOOD],16,18,83,49), (END_GRAIN,14,18,101,49),
        (TRIMS[BRASS],10,7,83,69), (TRIMS[RED],14,12,95,69),
        (TRIMS[IVORY],3,2,111,69)
    ]:
        a,b,rw,rh = rect
        u,v = a+(rw-w)//2,b+(rh-h)//2
        islands.append((u,v,w,h,x,y))
        result[y-1:y+h+1,x-1:x+w+1] = np.pad(data[v:v+h,u:u+w],((1,1),(1,1),(0,0)),mode='edge')
    image = bpy.data.images.new('Automatic buffer • UV',128,128,alpha=True)
    image.filepath_raw = str(output)
    image.file_format = 'PNG'
    image.pixels.foreach_set(result[::-1].ravel())
    image.save()
    bpy.data.images.remove(image)

    def convert(offset,width,height):
        for u,v,w,h,x,y in islands:
            dx,dy = offset[0]-u,offset[1]-v
            if 0<=dx<=w-width and 0<=dy<=h-height:
                return x+dx,y+dy
        raise ValueError(f'Unmapped buffer face {tuple(offset)}, size {width} x {height}')
    return convert
