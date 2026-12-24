"""Generate the block mesh, pixel art and inventory projection. Requires Pillow."""
from pathlib import Path
import json
from PIL import Image, ImageDraw, ImageColor

common = Path(__file__).resolve().parents[1] / 'mods/playground/Common'
folder = common / 'Blocks/Pandi'
atlas = Image.new('RGBA', (64, 64))
draw = ImageDraw.Draw(atlas)
ink = '#101a32'
snow = '#fff5db'
gold = '#ffba44'
for y in range(32):
    for x in range(32):
        edge = min(x, y, 31-x, 31-y)
        colors = [ink, '#11707a', '#23c3b4', '#71edcf', '#137885', ink, '#526078']
        color = colors[edge] if edge < 7 else ['#263450', '#2a3956'][(x+y)%2]
        if edge in (5, 6) and (x if y<7 or y>24 else y)%4 == 1:
            color = '#b2c7d7'
        atlas.putpixel((x,y), ImageColor.getcolor(color, 'RGBA'))
for x in [2,27]:
    for y in [2,27]:
        draw.rectangle((x,y,x+2,y+2),fill=gold)
        draw.point((x,y),fill=snow)
# Panda emblem
for x in (8,19):
    draw.ellipse((x,9,x+4,13),fill=ink)
draw.rounded_rectangle((9,10,22,21),radius=5,fill=snow)
for x in (11,17):
    draw.rounded_rectangle((x,14,x+3,17),radius=1,fill=ink)
    draw.point((x+1,15),fill='white')
draw.rectangle((15,18,16,19),fill=ink)
for y,c in enumerate(['#62dfc6','#159893','#15566c',ink]):
    draw.line((0,32+y,31,32+y),fill=c)
for x in (2,27):
    draw.rectangle((x,32,x+2,34),fill=gold)
draw.rectangle((32,0,63,31),fill=ink)
atlas.save(folder / 'Trampoline.png')

layout = {}
for face in ('top','bottom','left','right','front','back'):
    x,y = {'top':(0,0),'bottom':(32,0)}.get(face,(0,32))
    layout[face] = dict(offset=dict(x=x,y=y),mirror=dict(x=False,y=False),angle=0)
shape = dict(type='box',offset=dict(x=0,y=0,z=0),stretch=dict(x=1,y=1,z=1),
             settings=dict(size=dict(x=32,y=2,z=32)),textureLayout=layout,
             unwrapMode='custom',visible=True,doubleSided=False,shadingMode='standard')
node = dict(id='1',name='Pandi',position=dict(x=0,y=1,z=0),
            orientation=dict(x=0,y=0,z=0,w=1),shape=shape,children=[])
(folder / 'Trampoline.blockymodel').write_text(json.dumps(dict(nodes=[node],lod='auto'),indent=2)+'\n')

# Animate the height around the box centre and offset it to keep its base at y=0.
heights = [(0,2), (2,1.25), (6,9), (12,2), (16,3.2), (22,2)]
def track(stretch):
    return [dict(time=t, delta=dict(x=1,y=h/2,z=1) if stretch else dict(x=0,y=h/2-1,z=0),
                 interpolationType='smooth') for t,h in heights]

motion = dict(position=track(False), shapeStretch=track(True), orientation=[],
              shapeVisible=[], shapeUvOffset=[])
animation = dict(formatVersion=1, duration=22, holdLastKeyframe=True,
                 nodeAnimations={node['name']: motion})
(folder / 'Bounce.blockyanim').write_text(json.dumps(animation,indent=2)+'\n')

# Draw a raised, oblique view of the same mesh for the inventory.
icon = Image.new('RGBA',(256,256))
pen = ImageDraw.Draw(icon)
def project(x,y,h):
    return (78+5.25*x-2.125*y, 29+1.5*x+3.625*y+6*h)
for height in range(2,-1,-1):
    for y in range(32):
        for x in range(32):
            if height and x!=31 and y!=31:
                continue
            color = atlas.getpixel((x,y) if not height else (x if y==31 else y,31+height))
            pen.polygon([project(x+i,y+j,height) for i,j in [(0,0),(1,0),(1,1),(0,1)]],fill=color)
icon.resize((64,64), Image.Resampling.LANCZOS).save(common / 'Icons/ItemsGenerated/Pandi_Trampoline.png')
