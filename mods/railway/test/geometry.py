"""Regression tests for the exported models. Units are 1/32 of a tile."""
import itertools
import json
import struct
from pathlib import Path

COMMON = Path(__file__).resolve().parents[1] / 'resources/Common'
TILES = COMMON / 'Blocks/Tinkering/Rails'
CUSTOM = COMMON / 'Blocks/PandiRailway'
EPS = 0.0002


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


def check(path, dimensions):
    nodes = json.loads(path.read_text())['nodes']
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
    for name in ('Stop', 'Coupler'):
        model = json.loads((server / f'Models/Pandi_Rail_{name}.json').read_text())
        assert model['Model'] == f'Items/PandiRailway/{name}.blockymodel'
        assert model['Texture'] == 'Items/PandiRailway/Stop.png'
    rail = json.loads((TILES / 'Rail.blockymodel').read_text())['nodes']
    assert len(rail) == 11
    crowns = [n for n in rail if n['name'].startswith('Head')]
    assert len(crowns) == 2
    assert crowns[0]['shape']['textureLayout'] == crowns[1]['shape']['textureLayout']
    return struct.unpack('>II',(COMMON / texture).read_bytes()[16:24])


if __name__ == '__main__':
    models = [*TILES.glob('*.blockymodel'), *CUSTOM.glob('*.blockymodel')]
    dimensions = check_shared_sheet()
    for model in models:
        check(model, dimensions)
    items = COMMON / 'Items/PandiRailway'
    stop_dimensions = struct.unpack('>II',(items / 'Stop.png').read_bytes()[16:24])
    assert stop_dimensions == (128,128)
    for name in ('Stop', 'Coupler'):
        model = items / (name+'.blockymodel')
        check(model, stop_dimensions)
        models.append(model)
    check_switch()
    check_ramp_joints()
    for src, dst in [('Slope','Rail_Slope'),('Switch','Rail_T')]:
        assert (CUSTOM / (src+'.blockymodel')).read_bytes() == (TILES / (dst+'.blockymodel')).read_bytes()
    print(f'UV bounds and outward faces checked for {len(models)} models on {dimensions} and {stop_dimensions} textures.')
