"""build.py 가 지은 방을 빛마다 따로 굽는다. 앱은 이 장들을 실제 상태에 맞춰 더한다.

쓰는 법:  blender -b <방.blend> --factory-startup --python-exit-code 1 -P tools/room/render.py -- <나올 폴더> [옵션]
  --passes night,lamp,fill,hand,hide_cushion,hide_sofa,hide_tote,hide_blanket,depth   (기본: 모두)
  --size 1500x2400   --spp 512   --cam cam_home
한 빛만 켜고 나머지는 끈 채 굽는다. 결과는 선형 EXR(반정밀도)이고 pack.py 가 앱 자산으로 바꾼다.
"""
import argparse, json
import math
import os
import sys

import bpy

ap = argparse.ArgumentParser()
ap.add_argument("out")
ap.add_argument("--passes", default="night,lamp,fill,hand,hide_cushion,hide_sofa,hide_tote,hide_blanket,depth")
ap.add_argument("--size", default="1500x2400")
ap.add_argument("--spp", type=int, default=512)
ap.add_argument("--cam", default="cam_home")
a = ap.parse_args(sys.argv[sys.argv.index("--") + 1:])
os.makedirs(a.out, exist_ok=True)
S = bpy.context.scene

S.render.engine = "CYCLES"
prefs = bpy.context.preferences.addons["cycles"].preferences
for kind in ("OPTIX", "CUDA"):
    try:
        prefs.compute_device_type = kind
        prefs.get_devices()
        if any(d.type == kind for d in prefs.devices):
            break
    except TypeError:
        continue
for d in prefs.devices:
    d.use = d.type == prefs.compute_device_type
S.cycles.device = "GPU"
S.cycles.samples = a.spp
S.cycles.use_adaptive_sampling = True
S.cycles.adaptive_threshold = 0.008
S.cycles.use_denoising = True
S.cycles.denoiser = "OPENIMAGEDENOISE"
S.cycles.denoising_input_passes = "RGB_ALBEDO_NORMAL"
S.cycles.max_bounces = 8
S.cycles.diffuse_bounces = 5
S.cycles.glossy_bounces = 4
S.cycles.transmission_bounces = 6
S.cycles.sample_clamp_indirect = 6
S.cycles.caustics_reflective = S.cycles.caustics_refractive = False
S.render.use_persistent_data = True
S.render.resolution_x, S.render.resolution_y = map(int, a.size.split("x"))
S.render.resolution_percentage = 100
S.render.film_transparent = False
S.view_settings.view_transform = "Standard"
S.camera = bpy.data.objects[a.cam]
img = S.render.image_settings
if hasattr(img, "media_type"):
    img.media_type = "IMAGE"
img.file_format = "OPEN_EXR"
img.color_depth = "16"
img.color_mode = "RGB"
img.exr_codec = "ZIP"

world = S.world or bpy.data.worlds.new("world")
S.world = world
if not world.node_tree:
    world.use_nodes = True
bg = next(n for n in world.node_tree.nodes if n.type == "BACKGROUND")


def light(name, kind, color, energy, loc, target, **kw):
    l = bpy.data.lights.new(name, kind)
    l.color = color
    l.energy = energy
    for k, v in kw.items():
        setattr(l, k, v)
    o = bpy.data.objects.new(name, l)
    S.collection.objects.link(o)
    o.location = loc
    from mathutils import Vector
    o.rotation_euler = (Vector(target) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()
    o.hide_render = True
    return o


L = {
    # 달빛: 왼쪽 창을 지나 창살 무늬로 벽과 소파에. 창 전체의 푸른 하늘빛이 그림자를 채운다.
    "moon": light("moon", "SUN", (0.42, 0.60, 1.0), 1.55, (-1.95, 1.36, 1.6), (-0.06, 3.75, 1.10), angle=math.radians(1.1)),
    "sky": light("sky", "AREA", (0.26, 0.42, 1.0), 7.0, (-1.86, 1.36, 1.57), (0.4, 2.6, 0.7), shape="RECTANGLE", size=1.4, size_y=1.6),
    # 벨 위의 빛: 지금 누를 것이 무엇인지 알려 주는 단 하나의 따뜻한 빛. 색은 앱이 입힌다.
    "key": light("key", "AREA", (1, 1, 1), 2.0, (-0.30, 0.42, 1.16), (0.0, 0.79, 0.42), shape="RECTANGLE", size=0.14, size_y=0.34, spread=math.radians(42)),
    "rim": light("rim", "AREA", (1, 1, 1), 0.30, (0.46, 0.70, 0.62), (0.0, 0.785, 0.41), shape="RECTANGLE", size=0.05, size_y=0.26, spread=math.radians(60)),
    # 등을 켰을 때 천장에 한 번 튄 빛.
    "bounce": light("bounce", "AREA", (1.0, 0.66, 0.36), 9.0, (0.55, 2.7, 2.70), (0.1, 2.9, 0.4), shape="DISK", size=1.5),
    # 쿠션 밑의 폰이 스스로 내는 빛(cam_den), 그리고 열린 문으로 들어오는 복도 빛.
    "self": light("self", "AREA", (1, 1, 1), 0.55, (-0.215, 3.025, 0.522), (-0.215, 2.60, 0.60), shape="RECTANGLE", size=0.06, size_y=0.03),
    "hall": light("hall", "AREA", (1.0, 0.72, 0.45), 26.0, (0.55, -2.1, 2.5), (0.5, -1.4, 0.6), shape="DISK", size=0.5),
}
L["bounce"].visible_glossy = False


def emission(mat, strength):
    b = next(n for n in bpy.data.materials[mat].node_tree.nodes if n.type == "BSDF_PRINCIPLED")
    b.inputs["Emission Strength"].default_value = strength


HIDES = ("hide_cushion", "hide_sofa", "hide_tote", "hide_blanket")
# 고른 빛(fill)에서는 카메라에 보이지 않는 벽을 걷어 빛이 들게 한다. 쿠션 밑에서는 앞벽이 보이므로 둔다.
DEN = "den_seat" in bpy.data.objects
SHELL = [o for o in bpy.data.objects if o.name.startswith(("ceiling", "wall_right", "wall_left") + (() if DEN else ("wall_front",)))]


def only(name):
    for o in L.values():
        o.hide_render = True
    for m in ["glow_" + h for h in HIDES] + ["shade", "bulb"]:
        if m in bpy.data.materials:
            emission(m, 0)
    bg.inputs["Strength"].default_value = 0
    bg.inputs["Color"].default_value = (1, 1, 1, 1)
    for o in SHELL:
        o.hide_render = False
    if name == "night":
        L["moon"].hide_render = L["sky"].hide_render = False
    elif name == "lamp":
        emission("bulb", 260)
        emission("shade", 2.6)
        L["bounce"].hide_render = False
    elif name == "fill":
        bg.inputs["Strength"].default_value = 1.0
        for o in SHELL:
            o.hide_render = True
    elif name == "door":
        L["hall"].hide_render = False
    elif name == "self":
        L["self"].hide_render = False
    elif name == "hand":
        L["key"].hide_render = L["rim"].hide_render = False
    elif name in HIDES:
        emission("glow_" + name, 42)


def to_npy(path, position):
    """바깥 파이썬은 EXR을 못 읽으니 넘파이로 바꿔 둔다."""
    import numpy as np
    import OpenImageIO as oiio
    inp = oiio.ImageInput.open(path)
    sub = 0
    while inp.seek_subimage(sub, 0):
        spec = inp.spec()
        names = list(spec.channelnames)
        want = [i for i, n in enumerate(names) if ".Position." in n or n.startswith("Position.")] if position else [names.index(c) for c in "RGB"]
        if len(want) == 3:
            want.sort(key=lambda i: "XYZRGB".index(names[i][-1]) % 3)
            px = inp.read_image(sub, 0, 0, spec.nchannels, "float")[..., want]
            np.save(path[:-4] + ".npy", px.astype(np.float32 if position else np.float16))
            break
        sub += 1
    else:
        raise SystemExit("채널을 찾지 못함: " + path)
    inp.close()
    os.remove(path)


for p in a.passes.split(","):
    if p == "depth":
        # 화소마다의 세계 좌표. 물결은 이 거리로 가구를 따라 지나간다.
        vl = S.view_layers[0]
        vl.use_pass_position = True
        only("fill")
        S.cycles.samples = 1
        S.camera.data.dof.use_dof = False
        S.cycles.use_denoising = False
        S.cycles.pixel_filter_type = "BOX"
        S.cycles.filter_width = 0.01
        if hasattr(img, "media_type"):
            img.media_type = "MULTI_LAYER_IMAGE"
        img.file_format = "OPEN_EXR_MULTILAYER"
        img.color_depth = "32"
    else:
        only(p)
    S.render.filepath = os.path.join(a.out, p + ".exr")
    bpy.ops.render.render(write_still=True)
    to_npy(S.render.filepath, p == "depth")
    if p == "depth":
        # 앱이 화소의 자리를 되살리려면 카메라와 소리가 나는 자리를 알아야 한다.
        m, c = S.camera.matrix_world, S.camera.data
        col = lambda i, k=1: [round(k * m[r][i], 6) for r in range(3)]
        spots = {h: [round(v, 4) for v in bpy.data.objects[h].matrix_world.translation] for h in HIDES if h in bpy.data.objects}
        json.dump({"eye": col(3), "right": col(0), "up": col(1), "fwd": col(2, -1), "tan": round(math.tan(c.angle_y / 2), 6),
                   "bell": [0.0, 0.785, 0.42], "spots": spots}, open(os.path.join(a.out, "cam.json"), "w"))
    print("PASS", p, flush=True)
