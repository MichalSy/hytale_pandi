"""Generate Pandi's rideable cart, packed UV sheet, editable Blender file and preview."""
from math import pi, sin, cos
from pathlib import Path
import json

import bpy
import numpy as np
from mathutils import Quaternion, Vector

TREAD_SEGMENTS = 14
art = Path(__file__).resolve().parent
common = art.parent/'resources/Common'
items = common/'Items/PandiRailway'
rails = common/'Blocks/Tinkering/Rails'
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.engine = 'CYCLES'
scene.cycles.samples = 12
scene.cycles.use_denoising = True
scene.render.resolution_percentage = 100
scene.render.film_transparent = True
scene.view_settings.view_transform = 'Standard'
scene.world = bpy.data.worlds.new('Skylight')
scene.world.color = (.76,.84,.99)
scene.render.image_settings.file_format = 'PNG'
scene.render.image_settings.color_mode = 'RGBA'
bpy.context.preferences.filepaths.save_version = 0


def read_image(path):
    img = bpy.data.images.load(str(path))
    width,height = img.size
    data = np.empty(width*height*4,dtype=np.float32)
    img.pixels.foreach_get(data)
    bpy.data.images.remove(img)
    return data.reshape(height,width,4)[::-1]


def resample(image,w,h):
    def rows(src,n):
        scale = len(src)/n
        src_y = np.arange(len(src))
        out_y = np.arange(n)[:,None]*scale
        area = np.minimum(src_y+1,out_y+scale)-np.maximum(src_y,out_y)
        return np.tensordot(np.maximum(area,0)/scale,src,axes=(1,0))
    return rows(rows(image,h).swapaxes(0,1),w).swapaxes(0,1)


# The wheel faces share one UV island. The rest of the sheet uses the same
# worked edges and longitudinal oak grain as the sleepers and rolled rails.
def pack_atlas():
    fittings = read_image(art/'Fittings.png')
    track = read_image(rails/'Rail_Texture.png')
    sheet = np.zeros((256,256,4),dtype=np.float32)
    tiles = {}

    def put(name,u,v,w,h,data):
        tiles[name] = (u,v,w,h)
        sheet[v-1:v+h+1,u-1:u+w+1] = np.pad(data,((1,1),(1,1),(0,0)),mode='edge')

    def badge(name,u,v,n,cx,cy,rx,ry):
        src = fittings[cy-ry:cy+ry,cx-rx:cx+rx]
        pixels = resample(src,n,n)
        t = ((np.arange(n)+.5)/n-.5)*2
        pixels[:,:,3] = (t[:,None]**2+t[None,:]**2<=1)
        put(name,u,v,n,n,pixels)

    badge('wheel',1,1,72,312,304,275,277)
    badge('panda',75,1,76,937,302,274,276)
    badge('lamp',153,1,54,933,917,270,268)
    for i,(u,v) in enumerate(((1,266),(230,266),(1,311),(230,311))):
        put('oak'+str(i),1,79+i*30,152,28,resample(track[v:v+41,u:u+225],152,28))
    iron = track[378:414,131:211]
    put('iron',155,79,98,86,resample(iron,98,86))
    put('silver',155,167,98,20,resample(track[410:430,238:318],98,20))
    # Bake both brass fasteners into the strap. Spare the 16 separate decals
    # and spend those faces on a rounder tread, with no change in node count.
    strap = resample(iron[:,16:24],16,72)
    bolt = resample(fittings[652:1186,46:578],14,14)
    grid = (np.arange(14)-6.5)/7
    mask = grid[:,None]**2+grid[None,:]**2 <= 1
    for y in (6,52):
        strap[y:y+14,1:15][mask] = bolt[mask]
    put('strap',218,1,16,72,strap)

    # Unroll one continuous strip of forged steel. Each facet maps a
    # consecutive short arc, so the polished band runs around the wheel.
    w,h = 22,12
    strip = resample(track[1:241,485:508],w,TREAD_SEGMENTS*h)
    profile = np.interp(np.arange(w),[0,1,2,3,4,6,16,18,19,20,21],
                        [.35,.58,.34,.63,.94,.87,.82,1,.65,.38,.55])
    strip[:,:,:3] *= profile[None,:,None]
    for i in range(TREAD_SEGMENTS):
        put(f'tread{i}',155+(w+2)*(i%4),189+(h+2)*(i//4),w,h,strip[i*h:(i+1)*h])
    put('brass',1,199,62,54,resample(track[378:442,324:388],62,54))
    put('oxblood',65,199,88,54,resample(track[378:418,392:432],88,54)*[.48,.65,.7,1])
    put('rim',153,57,63,19,resample(track[243:263,1:241],63,19))
    out = bpy.data.images.new('Pandi • cart fittings',width=256,height=256,alpha=True)
    out.pixels.foreach_set(np.ascontiguousarray(sheet[::-1]).ravel())
    out.filepath_raw = str(items/'Cart.png')
    out.file_format = 'PNG'
    out.save()
    bpy.data.images.remove(out)
    return tiles


def material(path):
    mat = bpy.data.materials.new(path.stem)
    mat.use_nodes = True
    node = mat.node_tree.nodes.new('ShaderNodeTexImage')
    node.image = bpy.data.images.load(str(path))
    node.image.pack()
    node.interpolation = 'Closest'
    shader = mat.node_tree.nodes.get('Principled BSDF')
    mat.node_tree.links.new(node.outputs['Color'],shader.inputs['Base Color'])
    mat.node_tree.links.new(node.outputs['Alpha'],shader.inputs['Alpha'])
    shader.inputs['Roughness'].default_value = .66
    return mat


uvs = pack_atlas()
mat = material(items/'Cart.png')
bpy.ops.mesh.primitive_cube_add(size=1)
cube = bpy.context.object.data.copy()
bpy.data.objects.remove(bpy.context.object,do_unlink=True)
bpy.ops.mesh.primitive_plane_add(size=1)
plane = bpy.context.object.data.copy()
bpy.data.objects.remove(bpy.context.object,do_unlink=True)
rot = Quaternion((1,0,0),pi/2)
serial = 0
nodes = []
wheels = {}


def empty(name):
    obj = bpy.data.objects.new(name,None)
    scene.collection.objects.link(obj)
    obj.empty_display_size = 1
    obj.rotation_mode = 'QUATERNION'
    return obj


root = empty('Pandi Minecart')
root.rotation_quaternion = rot


def vec(seq,keys='xyz'):
    return {k:round(float(v),7) for k,v in zip(keys,seq)}


def piece(name,center,size=(),tile='iron',angle=0,axis=(0,1,0),parent=None,top=None):
    """Use Blender's local transforms for the game hierarchy. Child origins are wheel axles."""
    global serial
    serial += 1
    mesh = cube if len(size)==3 else plane
    owner,children = parent if parent else (root,nodes)
    if size:
        ob = bpy.data.objects.new(name,mesh.copy())
        scene.collection.objects.link(ob)
        ob.rotation_mode = 'QUATERNION'
        ob.scale = (*size,1) if len(size)==2 else size
    else:
        ob = empty(name)
    ob.parent = owner
    ob.location = center
    ob.rotation_quaternion = Quaternion(axis,angle)
    settings = {'isPiece':False}
    layout = {}
    stretch = [1,1,1]
    if size:
        quad = len(size)==2
        ob.data.materials.append(mat)
        uv = ob.data.uv_layers.active.data
        u,v,w,h = uvs[tile]
        density = min(5.5,w/max(size),h/size[1],h/size[2] if not quad and not tile.startswith('oak') else 20)
        if quad:
            dims = [w,h]
        else:
            dims = [min(90,max(2,round(value*density))) for value in size]
            if tile=='strap':
                dims = [16,72,16]
            if tile.startswith('oak') or tile=='rim':
                dims = [min(w,round(size[0]*6)),min(h,round(size[1]*6)),min(h,round(size[2]*6))]
        stretch[:len(size)] = [s/p for s,p in zip(size,dims)]
        settings = {'size':dict(zip('xyz',dims))}
        if quad:
            settings['normal'] = '+Z'
        for face in ob.data.polygons:
            i = max(range(3),key=lambda j: abs(face.normal[j]))
            side = (('left','right'),('bottom','top'),('back','front'))[i][face.normal[i]>0]
            a,b = [(2,1),(0,2),(0,1)][i]
            name = top if top and side=='top' else tile
            if name=='strap' and i==1:
                name='iron'
            x,y,rw,rh = uvs[name]
            pw,ph = dims[a],dims[b]
            assert pw<=rw and ph<=rh,(name,side,pw,ph)
            x += (rw-pw)//2
            y += (rh-ph)//2
            layout[side] = dict(offset=dict(x=x,y=y),mirror=dict(x=False,y=False),angle=0)
            for loop in face.loop_indices:
                local = ob.data.vertices[ob.data.loops[loop].vertex_index].co
                du,dv = (local[a]+.5)*pw,(local[b]+.5)*ph
                if side in ('right','back'):
                    du = pw-du
                if side!='top':
                    dv = ph-dv
                uv[loop].uv = ((x+du)/256,1-(y+dv)/256)
    shape = dict(type={0:'none',2:'quad',3:'box'}[len(size)],offset=vec((0,0,0)),stretch=vec(stretch),
                 settings=settings,textureLayout=layout,unwrapMode='custom',visible=True,
                 doubleSided=len(size)==2,shadingMode='standard' if size else 'flat')
    node = dict(name=ob.name,id=str(serial),position=vec(ob.location),
                orientation=vec(ob.rotation_quaternion,'wxyz'),shape=shape,children=[])
    children.append(node)
    return ob,node['children']


# 32 model units per world block at the stock vehicle scale of two.
piece('Cart',(0,24.5,-4.5))
piece('Mount-Attachment',(0,24.5,-4.5))
piece('Keel',(0,9,0),(11,4,19))
piece('Leaf spring',(0,11.5,0),(21,1,21),'rim')
piece('Floor frame',(0,13,0),(22,2,22),'iron')
for i in range(4):
    piece('Footwell',(0,14.4,(i-1.5)*4.5),(18,.8,4.5),'oak'+str(i))
# One low padded well leaves the whole floor free for the kneeling pose.
piece('Kneeling pad',(0,15,0),(17.7,.4,17.7),'oxblood')
for z in (-6,6):
    piece('Axle',(0,6.4,z),(14.3,2,2),'silver')
    for s in (-1,1):
        name = 'Wheel'+('F' if z>0 else 'R')+('L' if s>0 else 'R')
        parent = piece(name,(9*s,6.4,z))
        wheels[name] = parent[0]
        for face in (-1,1):
            piece('Spokes',(1.9*face,0,0),(8,8),'wheel',face*pi/2,parent=parent)
        # Fourteen tread faces form a true polygonal cylinder. The
        # asymmetric gold marker on the cap makes each revolution readable.
        n = TREAD_SEGMENTS
        for i in range(n):
            angle = 2*pi*i/n
            r = 4*cos(pi/n)
            piece('Tread',(0,-r*sin(angle),r*cos(angle)),(3.8,8*sin(pi/n)),
                  f'tread{i}',angle,(1,0,0),parent)

# Interlocking staves, solid corners and a narrow rail cap. Keep the rim
# wholly inside the 32-unit cell even with the two end lamps installed.
for side in range(4):
    angle = pi/2*side
    def panel(label,x,y,z,size,tile='iron',top=None):
        piece(label,(cos(angle)*x+sin(angle)*z,y,cos(angle)*z-sin(angle)*x),
              size,tile,angle,top=top)
    for n in range(3):
        panel('Oak stave',0,16+4*n,10.35,(18,4,1.7),'oak'+str((n+side)%4))
    panel('Skirt',0,13.4,11.25,(22 if side%2 else 23,1.2,.5),'rim')
    panel('Gilt line',0,26.35,10.4,(18,.7,2.1),'brass')
    panel('Rolled rim',0,27.6,10.4,(18,1.8,2.6),'rim',top='silver')
    if side%2:
        panel('Foundry mark',0,20,11.24,(9.4,9.4),'panda')
    else:
        panel('Lantern bracket',0,20,11.52,(6.4,7.2,.64))
        panel('Amber lantern',0,20,11.88,(6,6),'lamp')
        panel('Lantern hood',0,23.95,11.7,(7,.7,1),'brass')
for x in (-10.35,10.35):
    for z in (-10.35,10.35):
        piece('Corner brace',(x,20,z),(2.7,12,2.7),'strap')
        piece('Cap ferrule',(x,26.35,z),(2.7,.7,2.7),'brass')
        piece('Corner cap',(x,27.6,z),(2.7,1.8,2.7),'iron',top='silver')

(items/'Cart.blockymodel').write_text(json.dumps(dict(nodes=nodes,lod='auto'),separators=(',',':'))+'\n')
print('Cart exported:',serial,'nodes',len(wheels),'axles')
bpy.ops.object.camera_add(location=(56,-79,51))
cam = bpy.context.object
cam.data.type = 'ORTHO'
cam.data.ortho_scale = 45
cam.data.clip_end = 2000
cam.rotation_euler = (Vector((0,0,15))-cam.location).to_track_quat('-Z','Y').to_euler()
scene.camera = cam
bpy.ops.object.light_add(type='SUN',location=(22,-40,70))
sun = bpy.context.object
sun.rotation_euler = (-sun.location).to_track_quat('-Z','Y').to_euler()
sun.data.energy = 3.2
sun.data.angle = .23
scene.render.resolution_x = scene.render.resolution_y = 840
scene.render.filepath = '//Cart.png'
bpy.ops.wm.save_as_mainfile(filepath=str(art/'Cart.blend'),compress=True)
bpy.ops.render.render(write_still=True)
scene.render.resolution_x = scene.render.resolution_y = 64
scene.render.filepath = str(common/'Icons/ItemsGenerated/Rail_Kart.png')
bpy.ops.render.render(write_still=True)
