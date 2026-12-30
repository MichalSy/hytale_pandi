"""Run in an empty Blender session. Export 32 units per block to Y-up Hytale models."""
import json
from math import atan2, cos, hypot, pi, sin, sqrt
from pathlib import Path
import bpy
from mathutils import Quaternion, Vector

art = Path(__file__).resolve().parent
common = art.parent / 'resources/Common'
models = common / 'Blocks/PandiRailway'
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.engine = 'CYCLES'
scene.cycles.samples = 16
scene.cycles.use_denoising = True
scene.render.resolution_x = 2304
scene.render.resolution_y = 1456
scene.render.resolution_percentage = 100
scene.render.film_transparent = True
scene.view_settings.view_transform = 'Standard'
scene.world = bpy.data.worlds.new('Skylight')
scene.world.color = (.78, .87, 1.0)
scene.render.image_settings.file_format = 'PNG'
scene.render.image_settings.color_mode = 'RGBA'
import sys
sys.path.insert(0,str(art))
import railheads
rail_dir = common / 'Blocks/Tinkering/Rails'
rail_dir.mkdir(exist_ok=True,parents=True)
atlas = railheads.atlas_with_treads(bpy,art/'Materials.png',rail_dir/'Rail_Texture.png')
mat = bpy.data.materials.new('Oak • Steel • Brass')
mat.use_nodes = True
node = mat.node_tree.nodes.new('ShaderNodeTexImage')
node.image = atlas
node.interpolation = 'Closest'
bsdf = mat.node_tree.nodes.get('Principled BSDF')
mat.node_tree.links.new(node.outputs['Color'], bsdf.inputs['Base Color'])
mat.node_tree.links.new(node.outputs['Alpha'], bsdf.inputs['Alpha'])
bsdf.inputs['Roughness'].default_value = .68
to_blender = Quaternion((1, 0, 0), pi / 2)
from railheads import WOOD, IRON, POLISHED, BRASS, RED, IVORY, STRIPES, END
parts = {}

# Use shared primitive templates to avoid re-evaluating the whole scene for
# each individual fastener. The UV layer is unique to each exported piece.
bpy.ops.mesh.primitive_cube_add(size=1)
cube_mesh = bpy.context.object.data.copy()
bpy.data.objects.remove(bpy.context.object,do_unlink=True)
bpy.ops.mesh.primitive_plane_add(size=1)
plane_mesh = bpy.context.object.data.copy()
bpy.data.objects.remove(bpy.context.object,do_unlink=True)


def begin(name, origin):
    global parent, board_number
    board_number = 0
    parent = bpy.data.objects.new(name, None)
    scene.collection.objects.link(parent)
    parent.location = origin
    parts[name] = []


def box(name, material, pos, size, angle=0, axis=(1,0,0), stop=False, cap=None, ends=None, profile=None):
    """Use one full atlas, including distinct wood end grain and worn rail crowns."""
    ob = bpy.data.objects.new(name, cube_mesh.copy())
    scene.collection.objects.link(ob)
    ob.parent = parent
    if stop:
        # Keep the buffers near the far edge and out of the minecart body.
        pos = (pos[0],pos[1],pos[2]*.74-4.1)
        size = (size[0],size[1],size[2]*.74)
    ob.location = to_blender @ Vector(pos)
    ob.rotation_mode = 'QUATERNION'
    ob.rotation_quaternion = to_blender @ (Quaternion(axis, angle) if axis else angle)
    ob.scale = size
    ob.data.materials.append(mat)
    # The UV dimensions are whole pixels in the Hytale model. Physical dimensions
    # are independent, so even thin metal edges can show several texels of wear.
    global board_number
    timber = ends == END
    head = name == 'Head'
    plate = {'Tie plate':railheads.CHAIR, 'Curve plate':railheads.SHORT_CHAIR,
             'Inner plate':railheads.NARROW_CHAIR, 'Toe chair':railheads.TOE}.get(name)
    if timber:
        board = board_number % 4
        board_number += 1
        dims = [round(s*railheads.PITCH) for s in size]
        dims[1] = 18
    elif profile:
        dims = [railheads.WIDTH,profile[1],railheads.LENGTH]
    elif head:
        dims = [railheads.WIDTH,railheads.HEIGHT,round(size[2]*railheads.PITCH)]
    elif plate:
        dims = [plate[2],5,plate[3]]
    else:
        density = min(4,80/max(size))
        dims = [max(2,round(s*density)) for s in size]
        if name=='Warning plate':
            dims = [104,26,2]
    if name=='Oak transom':
        dims = [104,18,14]
    ob['dimensions_px'] = dims
    uv = ob.data.uv_layers.active.data
    for polygon in ob.data.polygons:
        side = max(range(3),key=lambda i: abs(polygon.normal[i]))
        face = (('left','right'),('bottom','top'),('back','front'))[side][polygon.normal[side]>0]
        tile = material
        if face=='top' and cap is not None:
            tile = cap
        if side==0 and ends is not None:
            tile = ends
        axes = [(2,1),(0,2),(0,1)][side]
        w,h = [dims[i] for i in axes]
        rect = railheads.TRIMS[tile]
        if profile and side!=1:
            pu,pv,pw,_ = railheads.PROFILE
            rect = (pu,pv+profile[0],pw,profile[1])
        elif profile:
            rect = railheads.STEEL
        elif head:
            rect = railheads.STEEL if side==1 else railheads.PROFILE
        elif timber and side==1:
            rect = railheads.BOARD[board]
        elif timber and side==2 and name!='Oak transom':
            rect = railheads.EDGE[board%2]
        elif timber and side==2:
            rect = railheads.BOARD[board]
        elif plate and face=='top':
            rect = plate
        u,v,rw,rh = rect
        assert w<=rw and h<=rh, (name,face,w,h,rect)
        u += (rw-w)//2
        v += (rh-h)//2
        ob[face] = [u,v]
        for j in polygon.loop_indices:
            co = ob.data.vertices[ob.data.loops[j].vertex_index].co
            a,b = [(co[i]+.5)*dims[i] for i in axes]
            # Match the game's local face axes in the editable Blender mesh.
            if face in ('right','back'):
                a = w-a
            if face != 'top':
                b = h-b
            uv[j].uv = ((u+a)/railheads.SIZE, 1-(v+b)/railheads.SIZE)
    parts[parent.name].append(ob)


def quad(label, center, size, angle, axis, uv_rect):
    """One two-sided face. Local +Z is the normal in both coordinate systems."""
    u,v,w,h = uv_rect
    ob = bpy.data.objects.new(label, plane_mesh.copy())
    scene.collection.objects.link(ob)
    ob.parent = parent
    ob.location = to_blender @ Vector(center)
    ob.rotation_mode = 'QUATERNION'
    ob.rotation_quaternion = to_blender @ (Quaternion(axis, angle) if axis else angle)
    ob.scale = (*size,1)
    ob.data.materials.append(mat)
    ob['dimensions_px'] = [w,h]
    ob['front'] = [u,v]
    uv = ob.data.uv_layers.active.data
    for j,loop in enumerate(ob.data.loops):
        x,y,_ = ob.data.vertices[loop.vertex_index].co
        uv[j].uv = ((u+(x+.5)*w)/railheads.SIZE, 1-(v+(.5-y)*h)/railheads.SIZE)
    parts[parent.name].append(ob)


def shaped_rails(index):
    rotation = Quaternion((1,0,0),-pi/2)
    if index==1:
        rotation = Quaternion((0,1,0),pi/2) @ rotation
    rect = railheads.TURNOUT if index==2 else railheads.BEND
    quad('Machined tread',(0,5.6,0),(32,32),rotation,None,rect)
    for (x,z),(x2,z2) in railheads.walls(railheads.track_outline(index)):
        dx,dz = x2-x,z2-z
        length = hypot(dx,dz)
        u,v,_,h = railheads.PROFILE
        w = max(1,round(length*railheads.PITCH))
        quad('Steel profile',((x+x2)/2,4.3,(z+z2)/2),(length,2.6),
             -atan2(dz,dx),(0,1,0),(u,v,w,h))


def sleeper(z, angle=0, vertical=0):
    def part(label,tile,x,h,w,t,d,ends=None):
        box(label,tile,(x,vertical+h*cos(angle),z+h*sin(angle)),(w,t,d),angle,ends=ends)
    part('Oak sleeper',WOOD,0,1.17,30,2.34,5.45,END)
    for sign in (-1,1):
        part('Tie plate',IRON,9*sign,2.67,8.9,.66,4.14)


def girder(x):
    box('Head',IRON,(x,4.3,0),(3,2.6,32))


def incline(x):
    # A single rotated box would stick out at one end and leave a gap at
    # the other. Stack slanted, opaque strips with their ends inside z=±16.
    # Each strip uses its own rows of the same steel profile as level track.
    rows = [0,1,6,11,16,railheads.HEIGHT]

    # A thin running surface leaves less than a quarter texel of bevel.
    depths = [0, .04, .68, 1.32, 1.96, 2.6]
    # Quantize shared boundaries before deriving centers. Independent rounding
    # at model export can otherwise produce coincident slivers along the seam.
    bounds = [round(sqrt(2)*d,4) for d in depths]
    for start,end,a,b in zip(rows,rows[1:],bounds,bounds[1:]):
        height = (b-a)/sqrt(2)
        center = 21.6 - (a+b)/2
        box('Inclined head',IRON,(x,center,0),(3,height,32*sqrt(2)-height),
            pi/4,profile=(start,end-start))


begin('Slope', (-48,12,0))
base = 16 + 5.6*(1-sqrt(2))
for x in (-9,9):
    incline(x)
    # Vertical supports meet the lower edge of the sleepers.
    for z in (-32/3,0):
        top = base-z-1.7
        box('Steel shoe',IRON,(x,1,z),(4.5,2,3.8))
        box('Trestle post',WOOD,(x,(top+2)/2,z),(3.7,top-2,3.4))
        box('Post stud',BRASS,(x,1,z+2.15),(1.2,1.2,.5))
    box('Low shoe',IRON,(x,(base-32/3-1.7)/2,32/3),(4.5,base-32/3-1.7,3.4))
for h in (3.4,21):
    box('Crossbar',IRON,(0,h,-32/3),(14.3,1.35,1.4))
for z in (-32/3,0,32/3):
    sleeper(z,pi/4,base-z)

begin('Switch', (0,12,0))
# Four separate through sleepers. No transverse timber across their ends.
for x in (-11.6,-3.9,3.9,11.6):
    box('Switch timber',WOOD,(x,1.17,0),(30,2.34,5.1),pi/2,(0,1,0),ends=END)
    box('Tie plate',IRON,(x,2.67,-9),(8.8,.66,4.35),pi/2,(0,1,0))
    box('Toe chair',IRON,(x,2.67,9),(4.4,.66,4.35),pi/2,(0,1,0))
    if abs(x)>9:
        sign = 1 if x>0 else -1
        box('Toe chair',IRON,(10.65*sign,2.67,13.35),(6.4,.66,2.7))
    else:
        box('Check rail',BRASS,(x,3.29,13.1),(.98,1.9,3.2))
shaped_rails(2)

begin('Buffer', (48,12,0))
for z in (-32/3,0,32/3):
    sleeper(z)
for x in (-9,9):
    girder(x)

# The frame stacks from the running surface up. Bounds are given before
# the common stop transform, so every pair of mating faces shares a datum.
def stop_piece(name, tile, x, width, bottom, top, back, front, **finish):
    box(name, tile, (x, (bottom+top)/2, (back+front)/2),
        (width, top-bottom, front-back), stop=True, **finish)


for x in (-9, 9):
    stop_piece('Rail shoe', IRON, x, 4.5, 5.6, 6, -15, -4, cap=POLISHED)
    stop_piece('Oak post', WOOD, x, 4, 6, 10.5, -14.5, -10)
    stop_piece('Heel block', IRON, x, 3.5, 6, 8, -10, -7)
    stop_piece('Anchor', BRASS, x, 1.25, 6.375, 7.625, -7, -6.5)

for h in (10.5, 17.75):
    stop_piece('Steel edge', IRON, 0, 31.5, h, h+.75, -15, -9, cap=POLISHED)
stop_piece('Oak transom', WOOD, 0, 26, 11.25, 17.75, -14.5, -10, ends=END)
stop_piece('Warning plate', STRIPES, 0, 26, 11.25, 17.75, -10, -9.5)
for x in (-14.25, 14.25):
    stop_piece('End strap', IRON, x, 2.5, 11.25, 17.75, -15, -9)
    for h in (12.5, 16.5):
        stop_piece('Strap rivet', BRASS, x, 1, h-.5, h+.5, -9, -8.5)

for x in (-9, 9):
    stop_piece('Buffer mount', IRON, x, 5, 12, 17, -9.5, -8.5)
    stop_piece('Plunger', POLISHED, x, 2.75, 13.125, 15.875, -8.5, -7.25)
    stop_piece('Buffer rim', POLISHED, x, 5.75, 11.625, 17.375, -7.25, -6.5)
    stop_piece('Rubber face', IRON, x, 5, 12, 17, -6.5, -5.75)

for x in (-12, 12):
    stop_piece('Lamp base', IRON, x, 4.5, 18.5, 19.5, -14.25, -9.75)
    stop_piece('Red reflector', RED, x, 3.5, 19.5, 22.5, -13.75, -10.25)
    stop_piece('Glass glint', IVORY, x-.75, .75, 21.25, 21.75, -10.25, -10)
    stop_piece('Visor', IRON, x, 4.5, 22.5, 23.25, -14.25, -9.75)
    stop_piece('Brass cap', BRASS, x, 2.5, 23.25, 23.875, -13.25, -10.75)

begin('Rail',(-66,-46,0))
for z in (-32/3,0,32/3):
    sleeper(z)
for x in (-9,9):
    girder(x)

for side, name, center in [(-1,'Rail_Corner_Left',-22),(1,'Rail_Corner_Right',22)]:
    begin(name,(center,-46,0))
    def radial(label,tile,r,h,angle,size,ends=None):
        box(label,tile,(side*(16-r*cos(angle)),h,16-r*sin(angle)),size,
            -side*angle,(0,1,0),ends=ends)
    for i in range(4):
        angle = pi*(i+.5)/8
        radial('Fan sleeper',WOOD,19.9,1.17,angle,(19.7,2.34,3.94),END)
        radial('Inner sleeper',WOOD,7.225,1.17,angle,(5.65,2.34,1.72),END)
        radial('Inner plate',IRON,7,2.67,angle,(7,.66,1.36))
        radial('Curve plate',IRON,25,2.67,angle,(7,.66,3))
    shaped_rails(int(side==1))

begin('Rail_Cross',(66,-46,0))
for z in (-12,-4,4,12):
    sleeper(z)
for side in (-9,9):
    for a,b in [(-16,-7.5),(-6.45,6.45),(7.5,16)]:
        box('Head',IRON,(side,4.3,(a+b)/2),(3,2.6,b-a))
    for a,b in [(-16,-10.5),(-6.45,6.45),(10.5,16)]:
        box('Head',IRON,((a+b)/2,4.3,side),(3,2.6,b-a),pi/2,(0,1,0))


# The low end of the ramp is +Z. The upright feet stand just beyond its
# last sleeper. Keep the beam below the tilted cart and the lamps outboard.
begin('SlopeBuffer', (144,12,0))
def end_piece(name, tile, x, width, bottom, top, front, back, **finish):
    box(name, tile, (x,(bottom+top)/2,(front+back)/2),
        (width,top-bottom,back-front), **finish)


for x in (-13.75,13.75):
    end_piece('Foot plate',IRON,x,4,0,1.5,14.4,16)
    end_piece('Oak upright',WOOD,x,3,1.5,8.6,14.55,15.95)
    end_piece('Foot stud',BRASS,x,1,.25,1.25,14.15,14.4)
    end_piece('Lamp base',IRON,x,3.75,14.6,15.35,13.6,15.8)
    end_piece('Red reflector',RED,x,3,15.35,18.1,13.8,15.6)
    end_piece('Glass glint',IVORY,x-.6,.65,17,17.5,13.6,13.8)
    end_piece('Visor',IRON,x,3.75,18.1,18.75,13.6,15.8)
    end_piece('Brass cap',BRASS,x,2,18.75,19.25,14,15.4)
for h in (8.6,13.95):
    end_piece('Steel edge',IRON,0,31.5,h,h+.65,13.45,16,cap=POLISHED)
end_piece('Oak transom',WOOD,0,26,9.25,13.95,13.75,15.75,ends=END)
end_piece('Warning plate',STRIPES,0,26,9.25,13.95,13.5,13.75)
for x in (-14.25,14.25):
    end_piece('End strap',IRON,x,2.5,9.25,13.95,13.45,16)
    for h in (10.25,12.95):
        end_piece('Strap rivet',BRASS,x,1,h-.5,h+.5,13.15,13.45)
for x in (-9,9):
    # All parts over the rails must clear the running plane y + z = 21.6.
    end_piece('Buffer mount',IRON,x,4,9.8,13.8,13.1,13.5)
    end_piece('Plunger',POLISHED,x,2.5,10.55,13.05,12.6,13.1)
    end_piece('Buffer rim',POLISHED,x,4.5,9.75,13.85,12.25,12.6)
    end_piece('Rubber face',IRON,x,4,10,13.6,11.9,12.25)


def export(path, objects):
    nodes = []
    for i,ob in enumerate(objects,1):
        p = to_blender.inverted() @ ob.location
        q = to_blender.inverted() @ ob.rotation_quaternion
        size = list(ob['dimensions_px'])
        is_quad = len(size)==2
        faces = ('front',) if is_quad else ('top','bottom','front','back','left','right')
        layout = {}
        for face in faces:
            x,y = ob[face]
            layout[face] = dict(offset=dict(x=x,y=y),mirror=dict(x=False,y=False),angle=0)
        stretch = [round(s/d,8) for s,d in zip(ob.scale,size)]
        if is_quad:
            stretch.append(1)
        settings = dict(size=dict(zip('xyz',size)))
        if is_quad:
            settings['normal'] = '+Z'
        shape = dict(type='quad' if is_quad else 'box',offset=dict(x=0,y=0,z=0),
                     stretch=dict(zip('xyz',stretch)),settings=settings,textureLayout=layout,
                     unwrapMode='custom',visible=True,doubleSided=is_quad,shadingMode='standard')
        nodes.append(dict(name=ob.name,id=str(i),position=dict(zip('xyz',map(lambda f:round(f,5),p))),
                          orientation=dict(zip('wxyz',[round(s,7) for s in q])),shape=shape,children=[]))
    path.write_text('{\n  "nodes": [\n    '+',\n    '.join(json.dumps(n,separators=(',',':')) for n in nodes)
                    +'\n  ],\n  "lod": "auto"\n}\n')
    print(path.name,len(nodes),'parts')


for name,objects in parts.items():
    folder = rail_dir if name.startswith('Rail') else models
    if name == 'SlopeBuffer':
        objects = parts['Slope'] + objects
    export(folder / (name+'.blockymodel'),objects)
for name,source in [('Rail_Slope','Slope'),('Rail_T','Switch')]:
    export(rail_dir / (name+'.blockymodel'),parts[source])
if '--export-only' in sys.argv:
    raise SystemExit(0)

# The export reuses the ramp geometry. Show it as linked meshes under the
# second buffer in the editable scene as well.
for source in parts['Slope']:
    copy = source.copy()
    copy.parent = parts['SlopeBuffer'][0].parent
    scene.collection.objects.link(copy)
    parts['SlopeBuffer'].append(copy)

bpy.ops.object.camera_add(location=(65,-290,340))
cam = bpy.context.object
cam.rotation_euler = (Vector((0,-15,6))-cam.location).to_track_quat('-Z','Y').to_euler()
cam.data.type = 'ORTHO'
cam.data.ortho_scale = 212
cam.data.clip_end = 1000
scene.camera = cam
bpy.ops.object.light_add(type='SUN', location=(-35,-50,85))
sun = bpy.context.object
sun.rotation_euler = (-sun.location).to_track_quat('-Z','Y').to_euler()
sun.data.energy = 3.45
sun.data.angle = .24
bpy.ops.object.select_all(action='DESELECT')
scene.render.filepath = '//Railway.png'
bpy.context.preferences.filepaths.save_version = 0
bpy.ops.wm.save_as_mainfile(filepath=str(art/'Railway.blend'),compress=True)
if '--reconnect' in sys.argv:
    # Render the two sides of one gap and the same tiles after placing one rail.
    for group in parts.values():
        for ob in group:
            ob.hide_render = True

    def track_piece(name, x, y, turns):
        anchor = bpy.data.objects.new('Tile',None)
        scene.collection.objects.link(anchor)
        anchor.location = (x*32,y*32,0)
        anchor.rotation_euler.z = turns*pi/2
        for source in parts[name]:
            copy = source.copy()
            copy.parent = anchor
            copy.hide_render = False
            scene.collection.objects.link(copy)

    def surface(color):
        material = bpy.data.materials.new('Slate')
        material.use_nodes = True
        shader = material.node_tree.nodes.get('Principled BSDF')
        shader.inputs['Base Color'].default_value = (*color,1)
        shader.inputs['Roughness'].default_value = .93
        return material

    slate = [surface((.075,.104,.128)),surface((.085,.116,.14))]
    floor = surface((.03,.04,.05))
    bpy.ops.mesh.primitive_cube_add(size=1,location=(0,0,-3.15))
    bpy.context.object.scale = (800,800,2)
    bpy.context.object.data.materials.append(floor)
    for i,x in enumerate((-4,1)):
        for y in range(3):
            for j in range(4):
                bpy.ops.mesh.primitive_cube_add(size=1,location=((x+j)*32,(y-1)*32,-1))
                tile = bpy.context.object
                tile.scale = (31.7,31.7,2)
                bpy.ops.object.transform_apply(location=False,rotation=False,scale=True)
                tile.data.materials.append(slate[(j+y)%2])
                tile.modifiers.new('Rim','BEVEL').width = .35
        track_piece('Rail',x,0,0)
        track_piece('Buffer',x,1,0)
        track_piece('Buffer',x+3,-1,-1)
        if i==0:
            track_piece('Buffer',x,-1,2)
            track_piece('Buffer',x+2,-1,1)
        else:
            track_piece('Rail_Corner_Left',x,-1,2)
            for j in (1,2):
                track_piece('Rail',x+j,-1,1)
    cam.location = (0,-235,350)
    cam.rotation_euler = (Vector((0,0,1))-cam.location).to_track_quat('-Z','Y').to_euler()
    cam.data.ortho_scale = 314
    scene.render.resolution_x,scene.render.resolution_y = 1640,594
    scene.render.filepath = str(art/'Reconnect.png')
    bpy.ops.render.render(write_still=True)
    raise SystemExit(0)

bpy.ops.render.render(write_still=True)

# Isolated views are the source for the in-game icons.
scene.render.resolution_x = scene.render.resolution_y = 640
for name, view, focus, scale in [('Rail',(44,-68,112),2,46),('Rail_Corner_Left',(0,-44,95),2,37),
                                ('Rail_Cross',(0,-42,90),2,35),('Switch',(0,-42,90),2,35),('Slope',(76,-93,42),17,55),('Buffer',(50,-92,60),10,46)]:
    for group,objects in parts.items():
        for ob in objects:
            ob.hide_render = group != name
    origin = parts[name][0].parent.location
    cam.location = origin+Vector(view)
    cam.rotation_euler = (origin+Vector((0,0,focus))-cam.location).to_track_quat('-Z','Y').to_euler()
    cam.data.ortho_scale = scale
    scene.render.filepath = '//'+name+'.png'
    bpy.ops.render.render(write_still=True)
