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
scene.cycles.samples = 8
scene.cycles.use_denoising = True
scene.render.resolution_x = 1440
scene.render.resolution_y = 740
scene.render.resolution_percentage = 100
scene.render.film_transparent = True
scene.view_settings.view_transform = 'Standard'
scene.world = bpy.data.worlds.new('Skylight')
scene.world.color = (.55, .65, .82)
scene.render.image_settings.file_format = 'PNG'
scene.render.image_settings.color_mode = 'RGBA'
atlas = bpy.data.images.load(str(models / 'Metalwork.png'))
atlas.pack()
mat = bpy.data.materials.new('Chestnut • Steel • Turquoise • Brass')
mat.use_nodes = True
node = mat.node_tree.nodes.new('ShaderNodeTexImage')
node.image = atlas
node.interpolation = 'Closest'
bsdf = mat.node_tree.nodes.get('Principled BSDF')
mat.node_tree.links.new(node.outputs['Color'], bsdf.inputs['Base Color'])
bsdf.inputs['Roughness'].default_value = .68
to_blender = Quaternion((1, 0, 0), pi / 2)
WOOD, METAL, TEAL, GOLD = range(4)
parts = {}


def begin(name, origin):
    global parent
    parent = bpy.data.objects.new(name, None)
    scene.collection.objects.link(parent)
    parent.location = origin
    parts[name] = []


def box(name, material, pos, size, angle=0, axis=(1,0,0), stop=False):
    bpy.ops.mesh.primitive_cube_add(size=1)
    ob = bpy.context.object
    ob.parent = parent
    ob.name = name
    ob.location = to_blender @ Vector(pos)
    ob.rotation_mode = 'QUATERNION'
    ob.rotation_quaternion = to_blender @ Quaternion(axis, angle)
    ob.scale = size
    ob.data.materials.append(mat)
    # Each tile is 64px square. Keep sampling away from neighbouring materials.
    u = 64*(material%2) + 5
    v = 64*(material//2) + 5 + len(parts[parent.name])%7
    uv = ob.data.uv_layers.active.data
    for polygon in ob.data.polygons:
        axes = [i for i in range(3) if abs(polygon.normal[i]) < .5]
        for j in polygon.loop_indices:
            co = ob.data.vertices[ob.data.loops[j].vertex_index].co
            a,b = [(co[i]+.5)*size[i] for i in axes]
            uv[j].uv = ((u+a)/128, 1-(v+b)/128)
    ob['atlas_offset'] = [u,v]
    ob['stop'] = stop
    parts[parent.name].append(ob)


def link(name, material, start, end, width, height):
    x,z = start
    dx,dz = end[0]-x,end[1]-z
    box(name,material,(x+dx/2,height,z+dz/2),(width,2,hypot(dx,dz)+.12),atan2(dx,dz),(0,1,0))


def sleepers():
    for z in (-12,0,12):
        box('Tie',WOOD,(0,1,z),(31,2,6))
        for x in (-12,12):
            box('Plate',TEAL,(x,2.4,z),(5,1,4))
            box('Bolt',GOLD,(x,3.2,z),(2,1,2))


begin('Slope', (-48,-12,0))
for x in (-9,9):
    box('Foot',TEAL,(x,1.5,0),(4,3,31))
    box('Pillar',TEAL,(x,15,-13),(4,27,4))
    box('Mid post',TEAL,(x,8,0),(4,13,4))
    box('Brace',TEAL,(x,14.7,-1),(4,3,39),pi/4)
    for h in (4,24):
        box('Pillar bolt',GOLD,(x,h,-10.8),(2,2,1))
    box('Inclined rail',METAL,(x,19.5,0),(4,2,32*sqrt(2)),pi/4)
for z in (-12,-4,4,12):
    box('Inclined tie',WOOD,(0,16.9-z,z),(30,2,6),pi/4)
    for x in (-12,12):
        box('Inclined shoe',TEAL,(x,18.75-z,z),(4,1,4),pi/4)
        box('Rivet',GOLD,(x,19.8-z,z),(1.6,1,1.6),pi/4)

begin('Switch', (0,0,0))
# Three pairs of open rail ends. Keep the entire rolling surface clear.
for x in (-12, -4, 4, 12):
    box('Oak bearer',WOOD,(x,1,-2),(6,2,25))
    for z in (-12, 4):
        box('Fishplate',TEAL,(x,2.25,z),(4,.6,5))
        box('Stud',GOLD,(x,2.9,z-1),(1.6,.8,1.6))
box('Approach tie',WOOD,(0,1,13.2),(31,2,5))
for x in (-12.5,12.5):
    box('Shoe',TEAL,(x,2.3,13.2),(4,.7,4))
    box('Bolt',GOLD,(x,3,13.2),(1.6,.8,1.6))
for z in (-9,9):
    box('Through rail',METAL,(0,3,z),(32,2,2.7))
for side in (-1,1):
    for radius,segments in [(7,4),(25,9)]:
        pts = [(side*(16-radius*cos(a*pi/2/segments)),16-radius*sin(a*pi/2/segments))
               for a in range(segments+1)]
        for i,(a,b) in enumerate(zip(pts,pts[1:])):
            # Slight height offsets keep crossed frogs and joints from z-fighting.
            height = 3.04 + .025*(i%2) + .05*(side==1) + .1*(radius==25)
            link('Switch blade', METAL, a,b,2.55,height)
    link('Check rail',GOLD,(side*4.8,14),(side*4.25,10.6),1.2,2.86)

begin('Buffer', (48,12,0))
sleepers()
for x in (-9,9):
    box('Rail',METAL,(x,3.25,0),(4,2.5,32))
for x in (-12,12):
    box('Block foot',TEAL,(x,5,-12),(7,4,8),stop=True)
    box('Upright',TEAL,(x,13,-13),(5,16,5),stop=True)
    for y in (8,17):
        box('Bolt',GOLD,(x,y,-10.3),(2,2,1),stop=True)
box('End beam',TEAL,(0,13,-13),(22,7,4),stop=True)
for x in (-6,0,6):
    box('Warning stripe',GOLD,(x,13,-10.88),(3,6.6,.5),-.39,(0,0,1),True)


def export(path, objects):
    nodes = []
    for i,ob in enumerate(objects,1):
        p = to_blender.inverted() @ ob.location
        q = to_blender.inverted() @ ob.rotation_quaternion
        u,v = ob['atlas_offset']
        layout = {face:dict(offset=dict(x=u,y=v),mirror=dict(x=False,y=False),angle=0)
                  for face in ('top','bottom','front','back','left','right')}
        size = [max(1,round(s)) for s in ob.scale]
        stretch = [round(s/d,6) for s,d in zip(ob.scale,size)]
        shape = dict(type='box',offset=dict(x=0,y=0,z=0),stretch=dict(zip('xyz',stretch)),
                     settings=dict(size=dict(zip('xyz',size))),textureLayout=layout,
                     unwrapMode='custom',visible=True,doubleSided=False,shadingMode='standard')
        nodes.append(dict(name=ob.name,id=str(i),position=dict(zip('xyz',map(lambda f:round(f,5),p))),
                          orientation=dict(zip('wxyz',[round(s,7) for s in q])),shape=shape,children=[]))
    path.write_text('{\n  "nodes": [\n    '+',\n    '.join(json.dumps(n,separators=(',',':')) for n in nodes)
                    +'\n  ],\n  "lod": "auto"\n}\n')
    print(path.name,len(nodes),'boxes')


for name,objects in parts.items():
    export(models / (name+'.blockymodel'),objects)
export(common/'Items/PandiRailway/Stop.blockymodel',[o for o in parts['Buffer'] if o['stop']])
bpy.ops.object.camera_add(location=(56,-207,152))
cam = bpy.context.object
cam.rotation_euler = (Vector((0,0,13))-cam.location).to_track_quat('-Z','Y').to_euler()
cam.data.type = 'ORTHO'
cam.data.ortho_scale = 175
cam.data.clip_end = 1000
scene.camera = cam
bpy.ops.object.light_add(type='SUN', location=(-35,-50,85))
sun = bpy.context.object
sun.rotation_euler = (-sun.location).to_track_quat('-Z','Y').to_euler()
sun.data.energy = 2.3
sun.data.angle = .24
bpy.ops.object.select_all(action='DESELECT')
scene.render.filepath = '//Railway.png'
bpy.context.preferences.filepaths.save_version = 0
bpy.ops.wm.save_as_mainfile(filepath=str(art/'Railway.blend'),compress=True)
bpy.ops.render.render(write_still=True)

# Orthographic inventory view of exactly the model exported above.
for group in ('Buffer', 'Slope'):
    for ob in parts[group]:
        ob.hide_render = True
cam.location = (0,-48,98)
cam.rotation_euler = (Vector((0,0,2))-cam.location).to_track_quat('-Z','Y').to_euler()
cam.data.ortho_scale = 35
scene.render.resolution_x = scene.render.resolution_y = 384
scene.render.filepath = '//Junction.png'
bpy.ops.render.render(write_still=True)
