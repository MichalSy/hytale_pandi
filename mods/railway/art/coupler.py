"""Export the cart drawbar with Blender in background mode. Uses the existing stop atlas."""
import json
from pathlib import Path

import bpy


ROOT = Path(__file__).resolve().parents[1] / "resources"
ITEMS = ROOT / "Common/Items/PandiRailway"
IRON = (1, 49, 80, 33)
STEEL = (1, 84, 80, 33)
BRASS = (83, 69, 10, 7)
atlas = bpy.data.images.load(str(ITEMS / "Stop.png"), check_existing=True)
assert tuple(atlas.size) == (128, 128)
nodes = []


def segment(name, z, width, height, length, tile=IRON, x=0):
    # Hytale X,Y,Z correspond to Blender X,Z,-Y.
    bpy.ops.mesh.primitive_cube_add(size=1, location=(x, -z, 0))
    obj = bpy.context.object
    obj.name = name
    obj.dimensions = (width, length, height)
    bpy.context.view_layer.update()
    sx, sz, sy = obj.dimensions
    assert (sx, sy, sz) == (width, height, length)
    size = [max(1, round(d * 2)) for d in (sx, sy, sz)]
    size[2] = min(size[2], 32)  # Keep the long shank inside the iron texture island.
    layout = {}
    u, v, w, h = tile
    for face, a, b in (("top", 0, 2), ("bottom", 0, 2), ("front", 0, 1),
                       ("back", 0, 1), ("left", 2, 1), ("right", 2, 1)):
        assert size[a] <= w and size[b] <= h
        offset = dict(x=u+(w-size[a])//2, y=v+(h-size[b])//2)
        layout[face] = dict(offset=offset, mirror=dict(x=False, y=False), angle=0)
    stretch = [d / px for d, px in zip((sx, sy, sz), size)]
    shape = dict(type="box", offset=dict(x=0, y=0, z=0), stretch=dict(zip("xyz", stretch)),
                 settings=dict(size=dict(zip("xyz", size))), textureLayout=layout,
                 unwrapMode="custom", visible=True, doubleSided=False, shadingMode="standard")
    position = dict(x=obj.location.x, y=obj.location.z, z=-obj.location.y)
    nodes.append(dict(name=name, id=str(len(nodes)+1), position=position,
                      orientation=dict(w=1, x=0, y=0, z=0), shape=shape, children=[]))


segment("Joint", 0, 3.5, 3.5, 3)
for sign, end in ((-1, "Rear"), (1, "Front")):
    segment(end+" pin", 0, .25, 1.5, 1.5, BRASS, x=sign*1.875)
    segment(end+" band", sign*1.75, 3.5, 3.5, .5, BRASS)
    segment(end+" shoulder", sign*2.5, 3, 3, 1, STEEL)
    segment(end+" shank", sign*7.5, 2, 2.5, 9)
    segment(end+" collar", sign*12.75, 3, 3, 1.5, STEEL)
    segment(end+" socket", sign*14.75, 4, 4, 2.5)

model = dict(nodes=nodes, lod="auto")
(ITEMS / "Coupler.blockymodel").write_text(json.dumps(model, separators=(",", ":"))+"\n")
definition = dict(Model="Items/PandiRailway/Coupler.blockymodel",
                  Texture="Items/PandiRailway/Stop.png", EyeHeight=0, MinScale=1, MaxScale=1,
                  HitBox=dict(Min=dict(X=-.0625, Y=-.0625, Z=-.5),
                              Max=dict(X=.0625, Y=.0625, Z=.5)))
(ROOT / "Server/Models/Pandi_Rail_Coupler.json").write_text(json.dumps(definition, indent=2)+"\n")
print("Coupler:", len(nodes), "boxes")
