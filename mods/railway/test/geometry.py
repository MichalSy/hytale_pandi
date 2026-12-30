"""Regression tests for the exported models. Units are 1/32 of a tile."""
import itertools
import json
import math
import os
import struct
import zipfile
from pathlib import Path

COMMON = Path(__file__).resolve().parents[1] / 'resources/Common'
TILES = COMMON / 'Blocks/Tinkering/Rails'
CUSTOM = COMMON / 'Blocks/PandiRailway'
EPS = 0.0002
WHEELS = {'WheelFL': (9, 6.4, 6), 'WheelFR': (-9, 6.4, 6),
          'WheelRL': (9, 6.4, -6), 'WheelRR': (-9, 6.4, -6)}


def dot(a, b):
    return sum(x*y for x, y in zip(a, b))


def xyz(obj):
    return tuple(obj[key] for key in 'xyz')


def basis(rotation):
    w = rotation['w']
    x, y, z = xyz(rotation)
    assert abs(w*w+x*x+y*y+z*z-1) < EPS
    return ((1-2*(y*y+z*z), 2*(x*y+w*z), 2*(x*z-w*y)),
            (2*(x*y-w*z), 1-2*(x*x+z*z), 2*(y*z+w*x)),
            (2*(x*z+w*y), 2*(y*z-w*x), 1-2*(x*x+y*y)))


def faces(node):
    shape = node['shape']
    assert not node['children'] and not any(xyz(shape['offset']))
    axes = basis(node['orientation'])
    center = xyz(node['position'])
    lengths = [shape['settings']['size'].get(k, 0)*shape['stretch'][k]/2 for k in 'xyz']
    quad = shape['type'] == 'quad'
    assert not quad or shape['settings']['normal'] == '+Z'
    for i in ([2] if quad else range(3)):
        edges = [(axes[j], lengths[j]) for j in range(3) if j != i]
        for sign in (-1, 1):
            if quad and sign == -1 and not shape['doubleSided']:
                continue
            normal = tuple(sign*x for x in axes[i])
            pos = tuple(x+lengths[i]*n for x, n in zip(center, normal))
            yield normal, pos, edges, node['name']


def coincident(a, b):
    # Only faces pointing in the same direction compete in the depth buffer.
    n, p, left, _ = a
    m, q, right, _ = b
    if dot(n, m) < 1-1e-10:
        return False
    delta = tuple(x-y for x, y in zip(p, q))
    if abs(dot(delta, n)) > EPS:
        return False
    # In-plane separating axes. A shared edge is a valid joint.
    for axis, _ in left+right:
        radius = sum(abs(dot(axis, u))*width for u, width in left+right)
        if abs(dot(delta, axis)) >= radius-EPS:
            return False
    return True


def check_uv(node, width, height):
    shape = node['shape']
    size = shape['settings']['size']
    expected = {'front': 'xy'}
    if shape['type'] == 'box':
        expected.update(back='xy', top='xz', bottom='xz', left='zy', right='zy')
    assert set(shape['textureLayout']) == set(expected)
    for face, axes in expected.items():
        region = shape['textureLayout'][face]
        assert region['angle'] == 0
        for axis, uv_axis, limit in zip(axes, 'xy', (width,height)):
            offset = region['offset'][uv_axis]
            assert size[axis] > 0 and 0 < offset < offset + size[axis] < limit, (node['name'],face)


def check_faces(path, nodes, dimensions):
    # Keep exports inside the size of the tested client models.
    assert 0 < len(nodes) <= 128, f'{path.name}: check node count in the release client'
    groups = {}
    for node in nodes:
        check_uv(node, *dimensions)
        for face in faces(node):
            key = tuple(round(v, 4) for v in face[0])
            groups.setdefault(key, []).append(face)
    for group in groups.values():
        for a,b in itertools.combinations(group, 2):
            assert not coincident(a,b), f'{path.name}: overlapping faces {a[3]} and {b[3]}'


def check(path, dimensions):
    check_faces(path, json.loads(path.read_text())['nodes'], dimensions)


def check_switch():
    nodes = json.loads((CUSTOM / 'Switch.blockymodel').read_text())['nodes']
    ties = [node for node in nodes if node['name'].startswith('Switch timber')]
    assert len(ties) == 4
    bounds = []
    for tie in ties:
        # All sleepers span the full width of the same three-port turnout.
        shape = tie['shape']
        assert abs(basis(tie['orientation'])[0][2]) > .999
        x = tie['position']['x']
        half = shape['settings']['size']['z'] * shape['stretch']['z'] / 2
        bounds.append((x-half, x+half))
    bounds.sort()
    for (_, end), (start, _) in itertools.pairwise(bounds):
        assert start-end >= 2.6-EPS, 'Switch sleeper gap too narrow'


def check_ramp_joints():
    # Masked side quads can leave rectangular outlines on selection. Keep
    # every part of the ramp solid and inside the slope's true silhouette.
    nodes = json.loads((TILES / 'Rail_Slope.blockymodel').read_text())['nodes']
    profiles = {-9: [], 9: []}
    for node in nodes:
        shape = node['shape']
        assert shape['type'] == 'box', 'Transparent side planes on the ramp'
        x,y,z = xyz(node['position'])
        if not node['name'].startswith('Inclined head'):
            continue
        assert abs(z) < EPS
        normal = basis(node['orientation'])[1]
        assert abs(normal[1]-2**-.5) < EPS and abs(normal[2]-normal[1]) < EPS
        w,h,d = (shape['settings']['size'][key]*shape['stretch'][key] for key in 'xyz')
        assert abs(w-3) < EPS and abs((h+d)*2**-.5-32) < EPS, 'Ramp overhang or gap'
        profiles[x].append((y+z+h*2**-.5, y+z-h*2**-.5))
    for sections in profiles.values():
        assert sections, 'Missing steel profile'
        sections.sort(reverse=True)
        assert abs(sections[0][0]-21.6) < EPS, 'Running height must match straight track'
        assert sections[0][0]-sections[0][1] <= .06, 'Upper bevel exceeds 0.03 units'
        assert abs(sections[-1][1]-(21.6-2.6*2**.5)) < EPS
        for (_, end), (start, _) in itertools.pairwise(sections):
            assert abs(end-start) < EPS, 'Gap or overlap between steel sections'

    # Compare both ends with level track and with the next ramp.
    def surfaces(name, y=0, z=0):
        nodes = json.loads((TILES / (name+'.blockymodel')).read_text())['nodes']
        for node in nodes:
            for normal, (px,py,pz), edges, label in faces(node):
                yield normal, (px,py+y,pz+z), edges, label
    ramp = list(surfaces('Rail_Slope'))
    for model, y, z in [('Rail',0,32), ('Rail',32,-32), ('Rail_Slope',32,-32)]:
        for a,b in itertools.product(ramp, surfaces(model,y,z)):
            assert not coincident(a,b), f'Ramp joint with {model}: {a[3]} overlaps {b[3]}'


def check_shared_sheet():
    texture = 'Blocks/Tinkering/Rails/Rail_Texture.png'
    assert list(TILES.glob('*.png')) == [COMMON / texture]
    server = COMMON.parent / 'Server'
    for item in (server / 'Item/Items').glob('Pandi_Rail_*.json'):
        block = json.loads(item.read_text())['BlockType']
        assert block['CustomModelTexture'][0]['Texture'] == texture
    item = json.loads((server / 'Item/Items/Rail/Rail.json').read_text())
    block = item['BlockType']
    assert block['CustomModelTexture'][0]['Texture'] == texture
    assert 'ConnectedBlockRuleSet' not in block
    for name, state in block['State']['Definitions'].items():
        assert (COMMON / state['CustomModel']).is_file(), name
        assert 'CustomModelTexture' not in state
    ramp = json.loads((TILES / 'Rail_Slope.blockymodel').read_text())['nodes']
    capped = json.loads((CUSTOM / 'SlopeBuffer.blockymodel').read_text())['nodes']
    assert capped[:len(ramp)] == ramp and len(capped) > len(ramp)
    for n in capped[len(ramp):]:
        x,y,z = xyz(n['position'])
        w,h,d = [n['shape']['settings']['size'][key]*n['shape']['stretch'][key] for key in 'xyz']
        assert abs(x)+w/2 <= 16+EPS and z+d/2 <= 16+EPS and z-d/2 > 0
        if abs(x)-w/2 < 10.5:
            assert y+z-(h+d)/2 > 21.6, 'Buffer intersects sloped running surface'
    rail = json.loads((TILES / 'Rail.blockymodel').read_text())['nodes']
    assert len(rail) == 11
    crowns = [n for n in rail if n['name'].startswith('Head')]
    assert len(crowns) == 2
    assert crowns[0]['shape']['textureLayout'] == crowns[1]['shape']['textureLayout']
    return struct.unpack('>II',(COMMON / texture).read_bytes()[16:24])


def check_wheel_poses(folder):
    # CartWheels selects a fixed angle by distance. A pose must never advance on its own.
    steps = 24
    files = [folder / f'PandiWheel{i}.blockyanim' for i in range(steps)]
    assert set(files) == set(folder.glob('*.blockyanim')), 'Expected wheel poses 0 through 23'
    for index, file in enumerate(files):
        clip = json.loads(file.read_text())
        assert clip['formatVersion'] == 1 and clip['duration'] > 0 and clip['holdLastKeyframe']
        assert clip['nodeAnimations'].keys() == WHEELS.keys(), f'{file.name}: wrong wheel targets'
        # Slots run about -X. CartWheels counts down for forward travel (model +Z).
        half = -math.pi * index / steps
        expected = (math.sin(half), 0, 0, math.cos(half))
        for name, channels in clip['nodeAnimations'].items():
            assert not any(v for k, v in channels.items() if k != 'orientation'), (file.name, name)
            keys = channels['orientation']
            assert [key['time'] for key in keys] == [0, clip['duration']], (file.name, name)
            for key in keys:
                q = key['delta']
                actual = (*xyz(q), q['w'])
                assert min(math.dist(actual, expected), math.dist(actual, [-v for v in expected])) < EPS, \
                    f'{file.name}: {name} must hold {15*index} degrees about -X'


def check_wheel(pivot):
    name = pivot['name']
    assert pivot['shape']['type'] == 'none', f'{name}: expected an empty axle pivot'
    caps, treads = [], []
    for node in pivot['children']:
        shape = node['shape']
        assert shape['type'] == 'quad' and shape['settings']['normal'] == '+Z' and shape['visible']
        assert not any(xyz(shape['offset'])), f'{name}: offset wheel surface'
        width, height = (shape['settings']['size'][a] * abs(shape['stretch'][a]) for a in 'xy')
        x, y, z = xyz(node['position'])
        tangent, _, normal = basis(node['orientation'])
        if abs(normal[0]) > 1-EPS:
            assert math.hypot(y, z) < EPS and x*normal[0] > 0, f'{name}: wheel face off centre or reversed'
            assert abs(width-8) < EPS and abs(height-8) < EPS, f'{name}: diameter must match CartWheels'
            caps.append(x)
        else:
            # The tread is a ring of quads. Each spans the axle and faces radially out.
            assert abs(x) < EPS and abs(tangent[0]) > 1-EPS, f'{name}: skewed tread'
            radius = math.hypot(y, z)
            assert abs(dot((x,y,z), normal)-radius) < EPS, f'{name}: tread facing inwards'
            assert abs(math.hypot(radius, height/2)-4) < EPS, f'{name}: tread misses wheel rim'
            treads.append((math.atan2(y, z), width, height))
    assert len(caps) == 2 and abs(sum(caps)) < EPS, f'{name}: expected two opposite wheel faces'
    assert len(treads) >= 8, f'{name}: incomplete wheel rim'
    regions = {tuple(n['shape']['textureLayout']['front']['offset'].values())
               for n in pivot['children'] if n['name'].startswith('Tread')}
    assert len(regions)==len(treads), f'{name}: repeated tread texture'
    treads.sort()
    step = math.tau / len(treads)
    for i, (angle, width, height) in enumerate(treads):
        assert abs(width-(max(caps)-min(caps))) < EPS, f'{name}: tread and cap widths disagree'
        assert abs(height-8*math.sin(step/2)) < EPS, f'{name}: wrong tread chord length'
        assert abs(angle-treads[0][0]-i*step) < EPS, f'{name}: gap or overlap around rim'


def check_rider_pose(anchor, pad_height):
    config = COMMON.parent/'Server/Item/Animations/PandiRailway.json'
    animations = json.loads(config.read_text())['Animations']
    assert set(animations) == {'PandiRailKneel','PandiRailKneelReverse'}

    def load(name):
        entry = animations['PandiRail'+name]
        path = f'Characters/Animations/PandiRailway/{name}.blockyanim'
        assert entry['ThirdPerson'] == entry['ThirdPersonMoving'] == path
        assert entry['Looping'] and entry['BlendingDuration'] == .05
        pose = json.loads((COMMON/path).read_text())
        assert pose['holdLastKeyframe']
        channels = pose['nodeAnimations']
        for node in channels.values():
            assert not node['shapeVisible'] and not node['shapeStretch'], 'Keep rider cosmetics visible'
            for prop in ('position','orientation'):
                if node[prop]:
                    first,last = node[prop]
                    assert first['time']==0 and last['time']==pose['duration'] and first['delta']==last['delta']
        return channels

    forward, reverse = load('Kneel'), load('KneelReverse')
    # Never claim Origin, Mount-Attachment or Pelvis in the action slot.
    assert set(forward)=={s+'-'+p for s in ('L','R') for p in ('Thigh','Calf','Foot')}
    assert set(reverse) == set(forward) | {'Belly'}
    assert not reverse['Belly']['position']
    assert basis(reverse['Belly']['orientation'][0]['delta']) == ((-1,0,0),(0,1,0),(0,0,-1))
    for side in ('L', 'R'):
        shift = forward[side+'-Thigh']['position']
        assert shift and xyz(shift[0]['delta']) == (0, 0, -9), f'{side}-Thigh: incorrect knee position'

    home = Path(os.environ.get('HYTALE_HOME',Path.home()/'.var/app/com.hypixel.HytaleLauncher/data/Hytale'))
    with zipfile.ZipFile(home/'install/release/package/game/latest/Assets.zip') as archive:
        def model(path):
            return json.loads(archive.read('Common/'+path+'.blockymodel'))['nodes']
        origin = next(n for n in model('Characters/Player') if n['name']=='Origin')
        boots = model('Cosmetics/Shoes/Boots_Leather') + model('Cosmetics/Shoes/HeavyBoots')

    front = check_leg_room(anchor, forward, origin, boots)
    rear = check_leg_room(anchor, reverse, origin, boots)
    # Preserve the 1.0.8 clearance above the cushion in both directions.
    assert abs(min(y for x,y,z in front) - pad_height - 2.9232) < EPS
    for (x,y,z), turned in zip(front,rear,strict=True):
        assert math.dist((-x,y,-z),turned) < EPS, 'Reverse seat changed leg height or placement'
    print('Both seated poses retain the original boot clearance above the cushion.')


def check_leg_room(anchor, channels, root, boots):
    """Measure the static knee pose on the installed player skeleton, including boot parts."""

    def add(a,b):
        return tuple(x+y for x,y in zip(a,b))

    def apply(axes,point):
        return tuple(dot(row,point) for row in zip(*axes))

    def compose(axes,rotation):
        return tuple(apply(axes,col) for col in basis(rotation))

    joints = {}
    corners = []
    def part(node,origin,axes):
        name = node['name']
        channel = channels.get(name,{})
        offset = xyz(node['position'])
        if name == 'Pelvis':
            # Native passenger seating cancels the 45-unit Mount-Attachment offset.
            offset = add(offset,(0,-45,0))
        if channel.get('position'):
            offset = add(offset,xyz(channel['position'][0]['delta']))
        pivot = add(origin,apply(axes,offset))
        axes = compose(axes,node['orientation'])
        if channel.get('orientation'):
            axes = compose(axes,channel['orientation'][0]['delta'])
        shape = node['shape']
        centre = add(pivot,apply(axes,xyz(shape['offset'])))
        joints[name] = (centre,axes)
        if shape['type']=='box':
            size = xyz(shape['settings']['size'])
            half = [a*abs(b)/2 for a,b in zip(size,xyz(shape['stretch']))]
            for signs in itertools.product((-1,1),repeat=3):
                x,y,z = add(centre,apply(axes,[a*b for a,b in zip(half,signs)]))
                assert max(abs(x),abs(z)) < 19, f'{name} touches cart wall: {x,y,z}'
                if name != 'Pelvis':
                    corners.append((x,y,z))
        for child in node.get('children',[]):
            if child['name']!='Belly':
                part(child,centre,axes)

    # At vehicle scale 2, the player uses twice as many units per block.
    part(root,tuple(2*a for a in anchor),((1,0,0),(0,1,0),(0,0,1)))
    assert math.dist(joints['Pelvis'][0], (0,55,0)) < EPS, 'Rider has lost the native seat height'
    for attachment in boots:
        for child in attachment.get('children',[]):
            part(child,*joints[attachment['name']])
    return corners


def check_cart(items):
    dimensions = struct.unpack('>II', (items / 'Cart.png').read_bytes()[16:24])
    assert dimensions == (256, 256), 'Unexpected cart texture size'
    path = items / 'Cart.blockymodel'
    roots = json.loads(path.read_text())['nodes']
    targets = {}
    ids = set()
    surfaces = []

    def visit(nodes, origin=(0, 0, 0)):
        for node in nodes:
            name, shape = node['name'], node['shape']
            assert node['id'] not in ids, f'Cart: duplicate node ID on {name}'
            ids.add(node['id'])
            axes = basis(node['orientation'])
            pos = tuple(a+b for a, b in zip(origin, xyz(node['position'])))
            if shape['type'] != 'none':
                assert shape['type'] in ('box', 'quad'), name
                # Translate wheel surfaces into the same space as the body and axle ends.
                surfaces.append(dict(node, position=dict(zip('xyz', pos))))
            if name in WHEELS or name in ('Cart', 'Mount-Attachment'):
                assert name not in targets, f'Cart: duplicate anchor or pivot {name}'
                targets[name] = pos
            children = node.get('children', [])
            if children or name in WHEELS:
                assert all(abs(axis[i]-1) < EPS for i, axis in enumerate(axes)), \
                    f'Cart: {name} must preserve local axes'
                visit(children, pos)
            if name in WHEELS:
                assert math.dist(pos, WHEELS[name]) < EPS, f'{name}: axle out of alignment at {pos}'
                check_wheel(node)

    visit(roots)
    assert len(ids) <= 128, 'Cart: check node count in the release client'
    check_faces(path, surfaces, dimensions)
    assert targets.keys() == WHEELS.keys() | {'Cart', 'Mount-Attachment'}, 'Missing cart anchor or wheel'
    for anchor in ('Cart', 'Mount-Attachment'):
        assert math.dist(targets[anchor], (0, 24.5, 0)) < EPS, f'{anchor}: seat must be centred'
    pad = next(node for node in surfaces if node['name'] == 'Kneeling pad')
    height = pad['shape']['settings']['size']['y'] * pad['shape']['stretch']['y']
    check_rider_pose(targets['Cart'], 2*pad['position']['y'] + height)
    check_wheel_poses(items / 'Wheels')


if __name__ == '__main__':
    models = [*TILES.glob('*.blockymodel'), *CUSTOM.glob('*.blockymodel')]
    dimensions = check_shared_sheet()
    for model in models:
        check(model, dimensions)
    items = COMMON / 'Items/PandiRailway'
    check_cart(items)
    check_switch()
    check_ramp_joints()
    for src, dst in [('Slope','Rail_Slope'),('Switch','Rail_T')]:
        assert (CUSTOM / (src+'.blockymodel')).read_bytes() == (TILES / (dst+'.blockymodel')).read_bytes()
    print(f'UV bounds and outward faces checked for {len(models)} models on the shared {dimensions} texture.')
    print('Cart UVs, outward faces, seat anchors, four wheel pivots and 24 distance-selected wheel poses checked.')
