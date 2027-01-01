"""build.py 의 icon 장면을 적응형 아이콘의 두 겹으로 굽는다: 바탕(천과 그림자)과 앞(벨과 폰).

쓰는 법:  blender -b <icon.blend> --factory-startup --python-exit-code 1 -P tools/room/icon.py -- <나올 폴더> [크기] [spp]
그다음:   python design/make_icons.py <나올 폴더>
"""
import math
import os
import sys

import bpy
from mathutils import Vector

a = sys.argv[sys.argv.index("--") + 1:]
OUT, SIZE, SPP = a[0], int(a[1]) if len(a) > 1 else 1024, int(a[2]) if len(a) > 2 else 256
S = bpy.context.scene
S.render.engine = "CYCLES"
prefs = bpy.context.preferences.addons["cycles"].preferences
for kind in ("OPTIX", "CUDA"):
    prefs.compute_device_type = kind
    prefs.get_devices()
    if any(d.type == kind for d in prefs.devices):
        break
for d in prefs.devices:
    d.use = d.type == prefs.compute_device_type
S.cycles.device = "GPU"
S.cycles.samples = SPP
S.cycles.use_denoising = True
S.cycles.sample_clamp_indirect = 6
S.render.resolution_x = S.render.resolution_y = SIZE
S.render.resolution_percentage = 100
S.view_settings.view_transform = "Filmic"
S.view_settings.look = "High Contrast"
S.view_settings.exposure = -0.35
S.render.image_settings.file_format = "PNG"
S.render.image_settings.color_mode = "RGBA"
S.render.image_settings.color_depth = "8"
S.world = S.world or bpy.data.worlds.new("w")
S.world.use_nodes = True
bg = next(n for n in S.world.node_tree.nodes if n.type == "BACKGROUND")
bg.inputs[0].default_value, bg.inputs[1].default_value = (1, 0.80, 0.70, 1), 0.10


def area(name, color, watts, loc, size, target=(0, 0, 0.1)):
    l = bpy.data.lights.new(name, "AREA")
    l.color, l.energy, l.size = color, watts, size
    o = bpy.data.objects.new(name, l)
    S.collection.objects.link(o)
    o.location = loc
    o.rotation_euler = (Vector(target) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()


area("key", (1, 0.90, 0.78), 30, (-0.75, -0.65, 1.15), 0.55)
area("rim", (1, 0.72, 0.52), 14, (1.0, 0.15, 0.75), 0.35)
# 폰 뒤로 번지는 불빛이 천에서 폰을 떼어 놓는다.
l = bpy.data.lights.new("halo", "POINT")
l.color, l.energy, l.shadow_soft_size = (1, 0.62, 0.30), 3.2, 0.05
o = bpy.data.objects.new("halo", l)
S.collection.objects.link(o)
o.location = (0.02, 0.36, 0.17)
glow = bpy.data.materials["glow_icon_phone"].node_tree
b = next(n for n in glow.nodes if n.type == "BSDF_PRINCIPLED")
# 화면은 눈에는 따뜻한 크림색으로, 벨과 천에는 그보다 센 불빛으로 닿는다.
path = glow.nodes.new("ShaderNodeLightPath")
mix = glow.nodes.new("ShaderNodeMix")
mix.data_type = "RGBA"
tone = [s for s in mix.inputs if s.type == "RGBA"]
tone[0].default_value, tone[1].default_value = (9.0, 4.6, 1.5, 1), (3.0, 2.15, 1.15, 1)
glow.links.new(path.outputs["Is Camera Ray"], mix.inputs[0])
glow.links.new(next(o for o in mix.outputs if o.type == "RGBA"), b.inputs["Emission Color"])
b.inputs["Emission Strength"].default_value = 1
front = [o for o in bpy.data.objects if o.type == "MESH" and o.name != "cloth"]
os.makedirs(OUT, exist_ok=True)
# 앞 겹: 천은 카메라에만 안 보이고 빛은 그대로 되비춘다.
S.render.film_transparent = True
bpy.data.objects["cloth"].visible_camera = False
S.render.filepath = os.path.join(OUT, "front.png")
bpy.ops.render.render(write_still=True)
# 바탕 겹: 벨과 폰은 안 보이고 그림자와 불빛만 남는다.
bpy.data.objects["cloth"].visible_camera = True
for o in front:
    o.visible_camera = False
S.render.film_transparent = False
S.render.filepath = os.path.join(OUT, "back.png")
bpy.ops.render.render(write_still=True)
print("ICON", OUT)
