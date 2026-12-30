"""Render a short motion preview from the exported wheel poses in Blender."""
import json
from pathlib import Path
from math import cos, pi
import bpy
from mathutils import Quaternion, Vector

art = Path(__file__).resolve().parent
output = art.parents[2]/'dist/railway/CartFrames'
output.mkdir(exist_ok=True,parents=True)
bpy.ops.wm.open_mainfile(filepath=str(art/'Cart.blend'))
scene = bpy.context.scene
cart = bpy.data.objects['Pandi Minecart']
clips = art.parent/'resources/Common/Items/PandiRailway/Wheels'
poses = [json.loads((clips/f'PandiWheel{i}.blockyanim').read_text())['nodeAnimations'] for i in range(24)]


def instance(source, parent=None):
    target = source.copy()
    scene.collection.objects.link(target)
    target.parent = parent
    for part in source.children:
        instance(part,target)
    return target


with bpy.data.libraries.load(str(art/'Railway.blend')) as (src,dst):
    dst.objects = src.objects
rail = next(o for o in dst.objects if o.name=='Rail')
for i in range(-4,5):
    instance(rail).location = (0,i*32,0)

# In Hytale the vehicle nose is local +Z, world forward at yaw zero is -Z.
# Put that nose along Blender +Y, then use the same signed slot as the server.
cart.rotation_quaternion = cart.rotation_quaternion @ Quaternion((0,1,0),pi)
cars = [cart,instance(cart)]
scene.render.resolution_x = 800
scene.render.resolution_y = 450
scene.cycles.samples = 3
scene.render.use_persistent_data = True
scene.render.film_transparent = False
scene.render.fps = 24
scene.frame_start = 1
scene.frame_end = 96
cam = scene.camera
cam.data.ortho_scale = 90
focus = Vector((0,0,15))
cam.location = focus+Vector((124,-46,35))
cam.rotation_euler = (focus-cam.location).to_track_quat('-Z','Y').to_euler()
bpy.ops.mesh.primitive_plane_add(size=2000,location=(0,0,-.02))
floor = bpy.context.object
mat = bpy.data.materials.new('Slate')
mat.diffuse_color = (.048,.096,.116,1)
floor.data.materials.append(mat)

# Use the same signed path distance and 24 poses as CartWheels.
for frame in range(1,97):
    t = min(1,max(0,(min(frame-1,96-frame)-4)/37))
    s = 18*(1-cos(pi*t))
    slot = round(-24*s/(8*pi))%24
    cam.location.y = -46 + (s-18)*.80
    cam.keyframe_insert('location',frame=frame)
    for i,car in enumerate(cars):
        car.location = (0,s-18+(i-.5)*32,3.2)
        car.keyframe_insert('location',frame=frame)
        for wheel in car.children:
            name = wheel.name.split('.')[0]
            if name not in poses[slot]:
                continue
            q = poses[slot][name]['orientation'][0]['delta']
            wheel.rotation_quaternion = Quaternion(tuple(q[k] for k in 'wxyz'))
            wheel.keyframe_insert('rotation_quaternion',frame=frame)
scene.render.filepath = str(output/'cart-')
bpy.ops.render.render(animation=True)
