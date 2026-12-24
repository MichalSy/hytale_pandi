"""Generate two pixel sprites and the one-shot trampoline burst."""
import json
from pathlib import Path
from PIL import Image, ImageDraw

pack = Path(__file__).resolve().parents[1] / 'mods/playground'
textures = pack / 'Common/Particles/Pandi'
effects = pack / 'Server/Particles/Pandi'
for path in (textures, effects):
    path.mkdir(parents=True, exist_ok=True)

def span(low, high):
    return dict(Min=low, Max=high)

def save(name, data):
    (effects / name).write_text(json.dumps(data, indent=2)+'\n')

def spark(name, points, colors, count, size, pitch):
    sprite = Image.new('RGBA', (16, 16))
    pen = ImageDraw.Draw(sprite)
    for scale, color in zip((1, .74, .44), colors):
        pen.polygon([(round(7.5+x*scale), round(7.5+y*scale)) for x,y in points], fill=color)
    sprite.resize((32,32), Image.Resampling.NEAREST).save(textures / (name+'.png'))
    save(name+'.particlespawner', dict(
        RenderMode='BlendLinear', ParticleRotationInfluence='Billboard',
        LightInfluence=0, LinearFiltering=False, ParticleRotateWithSpawner=False,
        MaxConcurrentParticles=count, TotalParticles=span(count,count),
        SpawnBurst=True, SpawnRate=span(count,count), ParticleLifeSpan=span(.38,.54),
        InitialVelocity=dict(Speed=span(2.1,3.2), Yaw=span(-180,180), Pitch=span(*pitch)),
        Particle=dict(Texture='Particles/Pandi/'+name+'.png', FrameSize=dict(Width=32,Height=32),
                      ScaleRatioConstraint='OneToOne',
                      InitialAnimationFrame=dict(FrameIndex=span(0,0), Scale=dict(X=span(*size)), Opacity=1),
                      Animation={
                          '0':dict(Scale=dict(X=span(.35,.35)),Opacity=1),
                          '20':dict(Scale=dict(X=span(1,1)),Opacity=1),
                          '65':dict(Opacity=1),
                          '100':dict(Scale=dict(X=span(.08,.08)),Opacity=0)
                      })))

spark('Pandi_Star', [(0,-7.5),(2,-2),(7,0),(2,2),(0,7.5),(-2,2),(-7,0),(-2,-2)],
      ['#f88921','#ffd64f','#fffde0'], 6, (.29,.40), (27,55))
spark('Pandi_Fleck', [(0,-7),(4,0),(0,7),(-4,0)],
      ['#069994','#29efce','#dfffff'], 6, (.13,.21), (14,36))
save('Pandi_Bounce.particlesystem',dict(BoundingRadius=2,CullDistance=24,Spawners=[
    dict(SpawnerId=name,FixedRotation=True,PositionOffset=dict(Y=.28),TotalSpawners=1)
    for name in ('Pandi_Star','Pandi_Fleck')]))
