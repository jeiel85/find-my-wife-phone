"""밤의 거실을 짓는다. 앱의 모든 그림(홈, 받는 쪽, 아이콘, 스토어)이 이 방 하나에서 나온다.

쓰는 법:  blender -b --factory-startup --python-exit-code 1 -P tools/room/build.py -- <나올.blend> [home|den|icon]
  home  찾는 폰의 화면: 낮은 탁자에 앉아 바라본 거실(cam_home)과 벽(cam_wall)
  den   찾아지는 폰의 화면: 쿠션 밑에 숨은 폰이 내다본 같은 거실(cam_den)
그다음:   tools/room/render.py 로 빛마다 따로 굽는다.

자리(미터, z가 위): 카메라는 (0, 0, 0.85), 낮은 탁자 앞 바닥에 앉은 눈높이. +y가 소파 쪽.
외부 파일(텍스처, 모델)은 하나도 쓰지 않는다. 재질은 모두 절차적이고, 쿠션과 담요는 천 계산으로 만든다.
"""
import math
import random
import sys

import bmesh
import bpy
from mathutils import Euler, Matrix, Vector, noise

ARGS = sys.argv[sys.argv.index("--") + 1:]
OUT, SCENE = ARGS[0], (ARGS[1:] or ["home"])[0]
random.seed(7)
S = bpy.context.scene
for o in list(bpy.data.objects):
    bpy.data.objects.remove(o)

INDIGO = (0.024, 0.036, 0.112)
CORAL = (0.760, 0.120, 0.066)
BUTTER = (0.820, 0.520, 0.130)
CREAM = (0.780, 0.720, 0.620)
PLASTER = (0.720, 0.680, 0.620)

SOFA_X = -0.10                      # 등이 세로 화면 안에 들어오도록 소파를 살짝 왼쪽으로
PHONE_W, PHONE_H, PHONE_T = 0.072, 0.150, 0.008


# ---- 재질 ------------------------------------------------------------------------------------

def material(name):
    m = bpy.data.materials.new(name)
    if not m.node_tree:
        m.use_nodes = True
    nt = m.node_tree
    bsdf = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
    return m, nt, bsdf


def tex_coord(nt, scale=(1, 1, 1), kind="Object", rot=(0, 0, 0)):
    c = nt.nodes.new("ShaderNodeTexCoord")
    mp = nt.nodes.new("ShaderNodeMapping")
    mp.inputs["Scale"].default_value = scale
    mp.inputs["Rotation"].default_value = rot
    nt.links.new(c.outputs[kind], mp.inputs["Vector"])
    return mp.outputs["Vector"]


def noise_tex(nt, vec, scale, detail=4, rough=0.55, distortion=0.0):
    n = nt.nodes.new("ShaderNodeTexNoise")
    n.inputs["Scale"].default_value = scale
    n.inputs["Detail"].default_value = detail
    n.inputs["Roughness"].default_value = rough
    n.inputs["Distortion"].default_value = distortion
    nt.links.new(vec, n.inputs["Vector"])
    return n.outputs["Fac"] if "Fac" in n.outputs else n.outputs[0]


def ramp(nt, fac, stops):
    r = nt.nodes.new("ShaderNodeValToRGB")
    e = r.color_ramp.elements
    while len(e) < len(stops):
        e.new(0.5)
    for el, (pos, col) in zip(e, stops):
        el.position = pos
        el.color = (*col, 1) if len(col) == 3 else col
    nt.links.new(fac, r.inputs["Fac"])
    return r.outputs["Color"]


def bump(nt, bsdf, height, strength, dist, prev=None):
    b = nt.nodes.new("ShaderNodeBump")
    b.inputs["Strength"].default_value = strength
    b.inputs["Distance"].default_value = dist
    nt.links.new(height, b.inputs["Height"])
    if prev is not None:
        nt.links.new(prev, b.inputs["Normal"])
    nt.links.new(b.outputs["Normal"], bsdf.inputs["Normal"])
    return b.outputs["Normal"]


def mix_color(nt, fac, a, b):
    m = nt.nodes.new("ShaderNodeMix")
    m.data_type = "RGBA"
    if isinstance(fac, (int, float)):
        m.inputs[0].default_value = fac
    else:
        nt.links.new(fac, m.inputs[0])
    for sock, v in ((m.inputs[6], a), (m.inputs[7], b)):
        if isinstance(v, tuple):
            sock.default_value = (*v, 1)
        else:
            nt.links.new(v, sock)
    return m.outputs[2]


def darker(c, f):
    return tuple(x * f for x in c)


def velvet(name, color, sheen=0.75):
    """결이 쓸린 벨벳: 큰 얼룩이 밝기를 흔들고, 잔털은 낮은 범프로."""
    m, nt, b = material(name)
    v = tex_coord(nt)
    brushed = noise_tex(nt, v, 9, 5, 0.6, 0.6)
    nt.links.new(ramp(nt, brushed, [(0.30, darker(color, 0.62)), (0.72, tuple(min(1, x * 1.35) for x in color))]), b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.72
    b.inputs["Specular IOR Level"].default_value = 0.25
    b.inputs["Sheen Weight"].default_value = sheen
    b.inputs["Sheen Roughness"].default_value = 0.32
    b.inputs["Sheen Tint"].default_value = (*tuple(min(1, x * 2.2 + 0.12) for x in color), 1)
    n1 = bump(nt, b, noise_tex(nt, v, 620, 2, 0.7), 0.35, 0.0009)
    bump(nt, b, noise_tex(nt, v, 26, 4, 0.6), 0.25, 0.006, n1)
    return m


def woven(name, color, scale=420, translucent=0.0, strength=0.7):
    """성긴 짜임: 가로세로 물결 둘을 겹친다."""
    m, nt, b = material(name)
    v = tex_coord(nt, kind="UV")
    waves = []
    for axis in ("X", "Y"):
        w = nt.nodes.new("ShaderNodeTexWave")
        w.bands_direction = axis
        w.inputs["Scale"].default_value = scale / 6.283
        w.inputs["Distortion"].default_value = 0.6
        w.inputs["Detail"].default_value = 1
        nt.links.new(v, w.inputs["Vector"])
        waves.append(w.outputs["Fac"])
    add = nt.nodes.new("ShaderNodeMath")
    add.operation = "MULTIPLY"
    nt.links.new(waves[0], add.inputs[0])
    nt.links.new(waves[1], add.inputs[1])
    tint = noise_tex(nt, v, 30, 4, 0.6)
    base = ramp(nt, tint, [(0.3, darker(color, 0.78)), (0.7, tuple(min(1, x * 1.12) for x in color))])
    nt.links.new(mix_color(nt, add.outputs[0], darker(color, 0.55), base), b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.9
    b.inputs["Specular IOR Level"].default_value = 0.15
    b.inputs["Sheen Weight"].default_value = 0.25
    bump(nt, b, add.outputs[0], strength, 0.0016)
    if translucent:
        out = next(n for n in nt.nodes if n.type == "OUTPUT_MATERIAL")
        t = nt.nodes.new("ShaderNodeBsdfTranslucent")
        t.inputs["Color"].default_value = (*color, 1)
        mx = nt.nodes.new("ShaderNodeMixShader")
        mx.inputs[0].default_value = translucent
        nt.links.new(b.outputs[0], mx.inputs[1])
        nt.links.new(t.outputs[0], mx.inputs[2])
        nt.links.new(mx.outputs[0], out.inputs["Surface"])
    return m


def wood(name, dark, light, grain=(1.2, 22, 22), rough=0.38, coat=0.0, planks=False):
    m, nt, b = material(name)
    v = tex_coord(nt, grain)
    flow = noise_tex(nt, v, 2.2, 6, 0.62, 1.4)
    fine = noise_tex(nt, tex_coord(nt, (grain[0] * 3, grain[1] * 9, grain[2] * 9)), 5, 3, 0.7)
    col = ramp(nt, flow, [(0.25, dark), (0.52, tuple((a + c) / 2 for a, c in zip(dark, light))), (0.78, light)])
    col = mix_color(nt, ramp(nt, fine, [(0.42, (0, 0, 0)), (0.62, (1, 1, 1))]), mix_color(nt, 0.45, col, darker(dark, 0.55)), col)
    normal = bump(nt, b, fine, 0.16, 0.0012)
    if planks:
        br = nt.nodes.new("ShaderNodeTexBrick")
        br.offset = 0.37
        br.inputs["Scale"].default_value = 1
        br.inputs["Brick Width"].default_value = 1.15
        br.inputs["Row Height"].default_value = 0.115
        br.inputs["Mortar Size"].default_value = 0.0016
        br.inputs["Color1"].default_value = (0.78, 0.78, 0.78, 1)
        br.inputs["Color2"].default_value = (1.12, 1.08, 1.02, 1)
        br.inputs["Mortar"].default_value = (0.12, 0.1, 0.08, 1)
        nt.links.new(tex_coord(nt), br.inputs["Vector"])
        mul = nt.nodes.new("ShaderNodeMix")
        mul.data_type = "RGBA"
        mul.blend_type = "MULTIPLY"
        mul.inputs[0].default_value = 1
        nt.links.new(col, mul.inputs[6])
        nt.links.new(br.outputs["Color"], mul.inputs[7])
        col = mul.outputs[2]
        inv = nt.nodes.new("ShaderNodeMath")
        inv.operation = "SUBTRACT"
        inv.inputs[0].default_value = 1
        nt.links.new(br.outputs["Fac"], inv.inputs[1])
        bump(nt, b, inv.outputs[0], 0.6, 0.002, normal)
    nt.links.new(col, b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = rough
    b.inputs["Coat Weight"].default_value = coat
    b.inputs["Coat Roughness"].default_value = 0.16
    return m


def plaster():
    m, nt, b = material("plaster")
    v = tex_coord(nt)
    big = noise_tex(nt, v, 1.6, 6, 0.6, 0.8)
    nt.links.new(ramp(nt, big, [(0.3, darker(PLASTER, 0.90)), (0.72, tuple(min(1, x * 1.05) for x in PLASTER))]), b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.92
    b.inputs["Specular IOR Level"].default_value = 0.2
    n1 = bump(nt, b, noise_tex(nt, tex_coord(nt, (1, 1, 2.2)), 6, 5, 0.52, 0.25), 0.26, 0.007)
    bump(nt, b, noise_tex(nt, v, 240, 2, 0.6), 0.18, 0.0008, n1)
    return m


def flat(name, color, rough=0.5, metallic=0.0, **kw):
    m, nt, b = material(name)
    b.inputs["Base Color"].default_value = (*color, 1)
    b.inputs["Roughness"].default_value = rough
    b.inputs["Metallic"].default_value = metallic
    for k, val in kw.items():
        b.inputs[k.replace("_", " ")].default_value = val
    return m


def brass(name="brass", rough=0.17):
    m, nt, b = material(name)
    v = tex_coord(nt)
    worn = noise_tex(nt, v, 38, 5, 0.65)
    nt.links.new(ramp(nt, worn, [(0.3, (0.56, 0.33, 0.11)), (0.7, (0.86, 0.58, 0.24))]), b.inputs["Base Color"])
    b.inputs["Metallic"].default_value = 1
    nt.links.new(ramp(nt, noise_tex(nt, v, 60, 4, 0.7), [(0.3, (rough, rough, rough)), (0.8, (rough + 0.16,) * 3)]), b.inputs["Roughness"])
    bump(nt, b, noise_tex(nt, v, 900, 2, 0.5), 0.05, 0.0002)
    return m


# ---- 모양 ------------------------------------------------------------------------------------

def link(mesh_or_curve, name, mat=None, loc=(0, 0, 0), rot=(0, 0, 0)):
    o = bpy.data.objects.new(name, mesh_or_curve)
    S.collection.objects.link(o)
    o.location = loc
    o.rotation_euler = rot
    if mat:
        mesh_or_curve.materials.append(mat)
    return o


def box(name, size, loc, mat, bevel=0.006, rot=(0, 0, 0), seg=3):
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1)
    bmesh.ops.scale(bm, vec=size, verts=bm.verts)
    if bevel:
        bmesh.ops.bevel(bm, geom=bm.edges[:], offset=bevel, segments=seg, profile=0.5, affect="EDGES")
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    me.shade_smooth()
    return link(me, name, mat, loc, rot)


def lathe(name, profile, mat, loc=(0, 0, 0), steps=96, rot=(0, 0, 0)):
    """(반지름, 높이) 점들을 z축으로 돌린다."""
    verts, faces = [], []
    n = len(profile)
    for i in range(steps):
        a = 2 * math.pi * i / steps
        verts += [(r * math.cos(a), r * math.sin(a), z) for r, z in profile]
    for i in range(steps):
        j = (i + 1) % steps
        for k in range(n - 1):
            faces.append((i * n + k, j * n + k, j * n + k + 1, i * n + k + 1))
    me = bpy.data.meshes.new(name)
    me.from_pydata(verts, [], faces)
    bm = bmesh.new()
    bm.from_mesh(me)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-6)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(me)
    bm.free()
    me.shade_smooth()
    return link(me, name, mat, loc, rot)


def tube(name, points, radius, mat, cyclic=False, loc=(0, 0, 0), rot=(0, 0, 0)):
    cu = bpy.data.curves.new(name, "CURVE")
    cu.dimensions = "3D"
    cu.bevel_depth = radius
    cu.bevel_resolution = 4
    sp = cu.splines.new("POLY")
    sp.points.add(len(points) - 1)
    for p, q in zip(sp.points, points):
        p.co = (*q, 1)
    sp.use_cyclic_u = cyclic
    return link(cu, name, mat, loc, rot)


def plump(name, size, loc, mat, bevel=0.05, bulge=0.02, wrinkle=0.004, seed=0, rot=(0, 0, 0), voxel=0.014):
    """속이 찬 쿠션 덩어리: 둥근 상자를 고르게 나눈 뒤 가운데를 부풀리고 잔주름을 준다."""
    o = box(name, size, loc, mat, bevel, rot, 6)
    o.data.remesh_voxel_size = voxel
    mod = o.modifiers.new("remesh", "REMESH")
    mod.mode = "VOXEL"
    mod.voxel_size = voxel
    dg = bpy.context.evaluated_depsgraph_get()
    me = bpy.data.meshes.new_from_object(o.evaluated_get(dg))
    o.modifiers.clear()
    old = o.data
    o.data = me
    bpy.data.meshes.remove(old)
    hx, hy, hz = (s / 2 for s in size)
    off = Vector((seed * 3.1, seed * 1.7, seed * 5.3))
    me.calc_normals_split() if hasattr(me, "calc_normals_split") else None
    normals = [v.normal.copy() for v in me.vertices]
    for v, n in zip(me.vertices, normals):
        u = v.co
        cx, cy, cz = (max(0.0, 1 - abs(a / h) ** 2.4) for a, h in ((u.x, hx), (u.y, hy), (u.z, hz)))
        soft = cx * cy * abs(n.z) + cx * cz * abs(n.y) + cy * cz * abs(n.x)
        edge = 1 - min(1, soft * 1.4)
        folds = noise.fractal(Vector((u.x * 7, u.y * 7, u.z * 13)) + off, 0.7, 2.1, 4)
        pull = abs(noise.noise(Vector((u.x * 24, u.y * 24, u.z * 24)) + off))
        v.co += n * (bulge * soft + wrinkle * folds - wrinkle * 0.9 * edge * pull)
    me.shade_smooth()
    me.update()
    return o


def rounded_rect(w, d, r, z, n=10):
    pts = []
    for cx, cy, a0 in ((w / 2 - r, d / 2 - r, 0), (-w / 2 + r, d / 2 - r, 90), (-w / 2 + r, -d / 2 + r, 180), (w / 2 - r, -d / 2 + r, 270)):
        for i in range(n + 1):
            a = math.radians(a0 + 90 * i / n)
            pts.append((cx + r * math.cos(a), cy + r * math.sin(a), z))
    return pts


def settle(o, frames):
    """천 계산을 돌리고 마지막 모습을 그대로 굳힌다."""
    S.frame_start, S.frame_end = 1, frames
    for f in range(1, frames + 1):
        S.frame_set(f)
    dg = bpy.context.evaluated_depsgraph_get()
    me = bpy.data.meshes.new_from_object(o.evaluated_get(dg), preserve_all_data_layers=True, depsgraph=dg)
    o.modifiers.clear()
    old = o.data
    o.data = me
    bpy.data.meshes.remove(old)
    S.frame_set(1)
    return o


def pillow(name, size, mat, pipe=None, pressure=3.4, n=46, seed=0):
    """두 장의 천을 가장자리에서 꿰매고 바람을 넣는다. 모서리가 뾰족해지고 솔기에 주름이 잡힌다."""
    w, h = size
    verts, faces, index = [], [], {}
    rnd = random.Random(seed)
    for side in (0, 1):
        for i in range(n + 1):
            for j in range(n + 1):
                edge = i in (0, n) or j in (0, n)
                key = (i, j, 0 if edge else side)
                if key in index:
                    continue
                index[key] = len(verts)
                z = 0 if edge else (0.004 if side else -0.004) + rnd.uniform(-0.0006, 0.0006)
                verts.append(((i / n - 0.5) * w, (j / n - 0.5) * h, z))
    get = lambda i, j, s: index[(i, j, 0 if i in (0, n) or j in (0, n) else s)]
    for side in (0, 1):
        for i in range(n):
            for j in range(n):
                f = [get(i, j, side), get(i + 1, j, side), get(i + 1, j + 1, side), get(i, j + 1, side)]
                faces.append(f if side else f[::-1])
    me = bpy.data.meshes.new(name)
    me.from_pydata(verts, [], faces)
    uv = me.uv_layers.new(name="UVMap")
    for l in me.loops:
        c = me.vertices[l.vertex_index].co
        uv.data[l.index].uv = (c.x, c.y)
    o = link(me, name, mat)
    g = S.gravity.copy()
    S.gravity = (0, 0, 0)
    mod = o.modifiers.new("cloth", "CLOTH")
    st = mod.settings
    st.quality = 7
    st.mass = 0.25
    st.tension_stiffness = st.compression_stiffness = 26
    st.shear_stiffness = 9
    st.bending_stiffness = 0.35
    st.use_pressure = True
    st.uniform_pressure_force = pressure
    settle(o, 26)
    S.gravity = g
    sub = o.modifiers.new("sub", "SUBSURF")
    sub.levels = sub.render_levels = 1
    o.data.shade_smooth()
    if pipe:
        ring = [(i, 0) for i in range(n)] + [(n, j) for j in range(n)] + [(i, n) for i in range(n, 0, -1)] + [(0, j) for j in range(n, 0, -1)]
        p = tube(name + "_pipe", [o.data.vertices[get(i, j, 0)].co[:] for i, j in ring], 0.0048, pipe, True)
        p.parent = o
    return o


def phone(name, loc, rot):
    """숨은 폰. 몸체와 화면 둘. 화면의 빛은 render.py 가 자리마다 켠다."""
    body = box(name, (PHONE_W, PHONE_H, PHONE_T), loc, MAT["phone"], 0.0035, rot)
    me = bpy.data.meshes.new(name + "_screen")
    x, y = PHONE_W / 2 - 0.003, PHONE_H / 2 - 0.003
    me.from_pydata([(-x, -y, 0), (x, -y, 0), (x, y, 0), (-x, y, 0)], [], [(0, 1, 2, 3)])
    m, nt, b = material("glow_" + name)
    b.inputs["Base Color"].default_value = (0.01, 0.01, 0.012, 1)
    b.inputs["Roughness"].default_value = 0.1
    b.inputs["Emission Color"].default_value = (1, 1, 1, 1)
    b.inputs["Emission Strength"].default_value = 0
    scr = link(me, name + "_screen", m)
    scr.parent = body
    scr.location = (0, 0, PHONE_T / 2 + 0.0006)
    return body


MAT = {
    "indigo": velvet("indigo", INDIGO),
    "coral": velvet("coral", CORAL, 0.6),
    "butter": woven("butter", BUTTER, 560),
    "cream": woven("cream", CREAM, 380, strength=0.9),
    "piping": velvet("piping", darker(INDIGO, 0.7), 0.4),
    "coral_pipe": velvet("coral_pipe", darker(CORAL, 0.6), 0.3),
    "butter_pipe": velvet("butter_pipe", darker(BUTTER, 0.6), 0.3),
    "blanket": woven("blanket", (0.74, 0.66, 0.54), 150, 0.5, 1.0),
    "canvas": woven("canvas", (0.70, 0.62, 0.48), 700, 0.34, 0.5),
    "walnut": wood("walnut", (0.052, 0.025, 0.014), (0.215, 0.116, 0.062), (1.0, 13, 13), 0.30, 0.35),
    "oak": wood("oak", (0.180, 0.095, 0.042), (0.420, 0.250, 0.125), (0.9, 12, 12), 0.42, 0.1, planks=True),
    "leg": wood("leg", (0.10, 0.045, 0.018), (0.30, 0.15, 0.07), (20, 20, 1.5), 0.4),
    "plaster": plaster(),
    "brass": brass(),
    "iron": flat("iron", (0.018, 0.016, 0.015), 0.42, 0.6),
    "phone": flat("phone", (0.02, 0.02, 0.025), 0.3, 0.4),
    "ceramic": flat("ceramic", (0.74, 0.69, 0.60), 0.28, Coat_Weight=0.5),
    "shade": None,
}


# ---- 방 --------------------------------------------------------------------------------------

def room():
    box("floor", (7, 7.5, 0.05), (0, 0.6, -0.025), MAT["oak"], 0)
    box("wall_back", (7, 0.1, 3.0), (0, 3.80, 1.5), MAT["plaster"], 0)
    box("skirting", (7, 0.016, 0.09), (0, 3.744, 0.045), flat("skirting", (0.62, 0.58, 0.52), 0.5), 0.004)
    # 왼쪽 벽의 창: 달빛이 창살 모양으로 벽과 소파에 떨어진다.
    x = -1.95
    y0, y1, z0, z1 = 0.62, 2.10, 0.72, 2.42
    wall = [((0.12, y0 + 3.2, 3.0), (x, (y0 - 3.2) / 2, 1.5)), ((0.12, 3.8 - y1, 3.0), (x, (3.8 + y1) / 2, 1.5)),
            ((0.12, y1 - y0, z0), (x, (y0 + y1) / 2, z0 / 2)), ((0.12, y1 - y0, 3.0 - z1), (x, (y0 + y1) / 2, (3.0 + z1) / 2))]
    for i, (s, l) in enumerate(wall):
        box(f"wall_left_{i}", s, l, MAT["plaster"], 0)
    frame = flat("frame", (0.5, 0.47, 0.42), 0.5)
    ym = (y0 + y1) / 2
    box("mullion_v", (0.05, 0.045, z1 - z0), (x, ym, (z0 + z1) / 2), frame, 0.003)
    for k in (1, 2):
        box(f"mullion_h{k}", (0.05, y1 - y0, 0.032), (x, ym, z0 + (z1 - z0) * k / 3), frame, 0.003)
    box("wall_right", (0.12, 7.5, 3.0), (2.5, 0.6, 1.5), MAT["plaster"], 0)
    box("wall_front", (7, 0.12, 3.0), (0, -3.0, 1.5), MAT["plaster"], 0)
    box("ceiling", (7, 7.5, 0.1), (0, 0.6, 2.85), MAT["plaster"], 0)


def sofa():
    x, ind, pipe = SOFA_X, MAT["indigo"], MAT["piping"]
    for sx in (-0.70, 0.70):
        for y in (2.80, 3.50):
            lathe(f"leg{sx}{y}", [(0, 0), (0.014, 0), (0.021, 0.135), (0, 0.135)], MAT["leg"], (x + sx, y, 0), 24)
    plump("sofa_base", (1.60, 0.90, 0.17), (x, 3.14, 0.215), ind, 0.035, 0.008, 0.002, 1)
    for i, sx in enumerate((-0.315, 0.315)):
        o = plump(f"seat{i}", (0.625, 0.70, 0.17), (x + sx, 3.03, 0.375), ind, 0.05, 0.026, 0.0045, 2 + i)
        tube(f"seat_pipe{i}", rounded_rect(0.625 - 0.03, 0.70 - 0.03, 0.045, 0.066), 0.0052, pipe, True, o.location[:])
    plump("sofa_back", (1.34, 0.20, 0.56), (x, 3.52, 0.545), ind, 0.07, 0.01, 0.003, 5)
    for i, sx in enumerate((-0.315, 0.315)):
        plump(f"back{i}", (0.62, 0.19, 0.40), (x + sx, 3.37, 0.655), ind, 0.075, 0.034, 0.006, 6 + i, (math.radians(-11), 0, 0))
    for i, sx in enumerate((-0.72, 0.72)):
        plump(f"arm{i}", (0.185, 0.90, 0.47), (x + sx, 3.14, 0.37), ind, 0.08, 0.014, 0.004, 9 + i)


def cushions():
    c = pillow("coral", (0.47, 0.47), MAT["coral"], MAT["coral_pipe"], 3.6, seed=1)
    c.location, c.rotation_euler = (SOFA_X - 0.235, 3.135, 0.668), (math.radians(66), math.radians(4), math.radians(9))
    b = pillow("butter", (0.43, 0.43), MAT["butter"], MAT["butter_pipe"], 3.2, seed=2)
    b.location, b.rotation_euler = (SOFA_X + 0.33, 3.185, 0.655), (math.radians(68), math.radians(-7), math.radians(-13))
    l = pillow("lumbar", (0.40, 0.25), MAT["cream"], None, 2.1, 36, seed=5)
    l.location, l.rotation_euler = (SOFA_X + 0.245, 3.045, 0.585), (math.radians(74), math.radians(3), math.radians(-4))


def blanket():
    """왼쪽 팔걸이와 방석에 걸쳐 흘러내린 담요."""
    w, h, nx, ny = 0.66, 1.25, 66, 125
    me = bpy.data.meshes.new("blanket")
    me.from_pydata([((i / nx - 0.5) * w, (j / ny - 0.5) * h, 0.012 * noise.noise(Vector((i * 0.1, j * 0.1, 0)))) for i in range(nx + 1) for j in range(ny + 1)], [],
                   [(i * (ny + 1) + j, (i + 1) * (ny + 1) + j, (i + 1) * (ny + 1) + j + 1, i * (ny + 1) + j + 1) for i in range(nx) for j in range(ny)])
    uv = me.uv_layers.new(name="UVMap")
    for l in me.loops:
        c = me.vertices[l.vertex_index].co
        uv.data[l.index].uv = (c.x, c.y)
    o = link(me, "blanket", MAT["blanket"], (SOFA_X - 0.60, 2.93, 0.76), (math.radians(3), math.radians(7), math.radians(82)))
    hit = [bpy.data.objects[n] for n in ("arm0", "seat0", "sofa_base", "floor", "hide_blanket")]
    for c in hit:
        col = c.modifiers.new("col", "COLLISION")
        c.collision.thickness_outer = 0.006
        c.collision.cloth_friction = 22
    mod = o.modifiers.new("cloth", "CLOTH")
    st = mod.settings
    st.quality = 8
    st.mass = 0.32
    st.tension_stiffness = st.compression_stiffness = 14
    st.shear_stiffness = 5
    st.bending_stiffness = 0.5
    st.air_damping = 1.6
    mod.collision_settings.distance_min = 0.006
    mod.collision_settings.use_self_collision = True
    mod.collision_settings.self_distance_min = 0.006
    settle(o, 62)
    for c in hit:
        c.modifiers.remove(c.modifiers["col"])
    sol = o.modifiers.new("thick", "SOLIDIFY")
    sol.thickness = 0.005
    sub = o.modifiers.new("sub", "SUBSURF")
    sub.levels = sub.render_levels = 1
    o.data.shade_smooth()


def rug():
    """짧은 털 깔개. 털 하나하나가 진짜라서 낮은 빛이 결을 드러낸다."""
    w, d, cx, cy = 2.5, 1.5, 0.0, 2.05
    base = flat("rug_base", (0.56, 0.49, 0.40), 0.95)
    box("rug", (w, d, 0.012), (cx, cy, 0.007), base, 0.004)
    m, nt, b = material("rug_hair")
    v = tex_coord(nt, kind="Object")
    line = nt.nodes.new("ShaderNodeTexWave")
    line.bands_direction = "DIAGONAL"
    line.inputs["Scale"].default_value = 1.5
    line.inputs["Distortion"].default_value = 1.2
    line.inputs["Detail"].default_value = 2
    nt.links.new(v, line.inputs["Vector"])
    nt.links.new(ramp(nt, line.outputs["Fac"], [(0.06, (0.30, 0.19, 0.13)), (0.12, (0.62, 0.55, 0.45))]), b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.85
    b.inputs["Sheen Weight"].default_value = 0.3
    count, k = 190_000, 4
    hair = bpy.data.hair_curves.new("rug_hair")
    hair.add_curves([k] * count)
    pos, rad = [], []
    rnd = random.Random(3)
    for _ in range(count):
        px, py = rnd.uniform(-w / 2, w / 2), rnd.uniform(-d / 2, d / 2)
        lean = Vector((noise.noise(Vector((px * 5, py * 5, 1))), noise.noise(Vector((px * 5, py * 5, 9))), 0)) * 0.016
        lean += Vector((rnd.gauss(0, 0.004), rnd.gauss(0, 0.004), 0))
        height = 0.017 + rnd.uniform(-0.004, 0.004)
        for i in range(k):
            t = i / (k - 1)
            pos += [px + lean.x * t * t, py + lean.y * t * t, 0.010 + height * t]
            rad.append(0.00105 * (1 - 0.55 * t))
    hair.attributes["position"].data.foreach_set("vector", pos)
    (hair.attributes.get("radius") or hair.attributes.new("radius", "FLOAT", "POINT")).data.foreach_set("value", rad)
    hair.materials.append(m)
    link(hair, "rug_hair", None, (cx, cy, 0))


def bell(y, z):
    before = set(bpy.data.objects)
    lathe("bell_base", [(0, 0), (0.088, 0), (0.091, 0.004), (0.091, 0.010), (0.087, 0.014), (0.074, 0.016), (0, 0.016)], MAT["iron"], (0, y, z))
    dome = [(0.0795, 0.0215), (0.0815, 0.0185), (0.0830, 0.0190), (0.0830, 0.0215)]
    for i in range(1, 25):
        a = math.radians(90 * i / 24)
        dome.append((0.0815 * math.cos(a) ** 0.92 if i < 24 else 0.0, 0.0215 + 0.062 * math.sin(a) ** 0.95))
    lathe("bell_dome", dome, MAT["brass"], (0, y, z), 160)
    top = z + 0.0835
    lathe("bell_collar", [(0, -0.002), (0.0125, -0.002), (0.0135, 0.001), (0.0115, 0.004), (0, 0.004)], MAT["brass"], (0, y, top), 64)
    lathe("bell_button", [(0, 0), (0.0052, 0), (0.0052, 0.013), (0.0125, 0.015), (0.0145, 0.018), (0.0135, 0.0225), (0.008, 0.0245), (0, 0.025)], MAT["brass"], (0, y, top), 64)
    for o in set(bpy.data.objects) - before:            # 손가락이 닿을 물건이라 실물보다 조금 크게
        o.scale = (1.14, 1.14, 1.14)
        o.location.z = z + (o.location.z - z) * 1.14


def table():
    """눈앞의 낮은 탁자와 그 위의 벨. 벨이 곧 '울리기' 단추다."""
    r, z, t = 0.66, 0.36, 0.030
    lathe("table", [(0, z - t), (r - 0.03, z - t), (r - 0.006, z - t * 0.6), (r, z - t * 0.35), (r - 0.003, z - 0.004), (r - 0.009, z), (0, z)], MAT["walnut"], (0, 0.76, 0), 160)
    for a in (40, 140, 220, 320):
        lathe(f"table_leg{a}", [(0, 0), (0.016, 0), (0.024, z - t), (0, z - t)], MAT["leg"], (0.42 * math.cos(math.radians(a)), 0.76 + 0.42 * math.sin(math.radians(a)), 0), 24)
    bell(BELL[1], z)
    mug()
    book = flat("book_cover", (0.045, 0.105, 0.095), 0.6)
    paper = flat("paper", (0.74, 0.70, 0.62), 0.9)
    rot = (0, 0, math.radians(-21))
    box("book_pages", (0.142, 0.198, 0.019), (0.325, 1.165, z + 0.0125), paper, 0.001, rot)
    box("book_top", (0.150, 0.206, 0.0026), (0.325, 1.165, z + 0.0235), book, 0.001, rot)
    box("book_bottom", (0.150, 0.206, 0.0026), (0.325, 1.165, z + 0.0015), book, 0.001, rot)


def mug():
    p = [(0, 0.004), (0.030, 0.004), (0.033, 0.000), (0.037, 0.003), (0.041, 0.020), (0.042, 0.088), (0.0405, 0.091), (0.0385, 0.088), (0.0375, 0.022), (0.032, 0.012), (0, 0.011)]
    lathe("mug", p, MAT["ceramic"], (-0.275, 1.19, 0.36))
    pts = [(0.041 + 0.026 * math.sin(math.pi * i / 16), 0, 0.022 + 0.046 * i / 16) for i in range(17)]
    tube("mug_handle", pts, 0.0048, MAT["ceramic"], False, (-0.275, 1.19, 0.36), (0, 0, math.radians(205)))


def side_table_and_lamp():
    x, y, z = LAMP[0], LAMP[1], 0.47
    lathe("side_top", [(0, z - 0.018), (0.185, z - 0.018), (0.192, z - 0.009), (0.188, z), (0, z)], MAT["walnut"], (x, y, 0), 96)
    lathe("side_stem", [(0, 0.014), (0.13, 0.014), (0.135, 0.005), (0.13, 0), (0, 0)], MAT["iron"], (x, y, 0), 64)
    lathe("side_pole", [(0.011, 0.01), (0.011, z - 0.018)], MAT["iron"], (x, y, 0), 32)
    lathe("lamp_foot", [(0, 0), (0.068, 0), (0.072, 0.006), (0.066, 0.014), (0.020, 0.024), (0.012, 0.050), (0.011, 0.235), (0, 0.235)], MAT["brass"], (x, y, z), 96)
    # 버섯 모양 젖빛 유리 갓: 켜면 갓 전체가 빛난다.
    m, nt, b = material("shade")
    b.inputs["Base Color"].default_value = (0.86, 0.66, 0.36, 1)
    b.inputs["Roughness"].default_value = 0.22
    b.inputs["Transmission Weight"].default_value = 0.35
    b.inputs["Subsurface Weight"].default_value = 0.0
    b.inputs["Coat Weight"].default_value = 0.6
    b.inputs["Emission Color"].default_value = (1.0, 0.56, 0.20, 1)
    b.inputs["Emission Strength"].default_value = 0
    R, H = 0.150, 0.118
    prof = [(R * 0.96, -0.004), (R, 0.0)] + [(R * math.cos(math.radians(90 * i / 22)), H * math.sin(math.radians(90 * i / 22))) for i in range(1, 22)] + [(0, H)]
    o = lathe("lamp_shade", prof, m, (x, y, z + 0.215), 128)
    sol = o.modifiers.new("thick", "SOLIDIFY")
    sol.thickness = 0.004
    lathe("lamp_bulb", [(0, -0.03), (0.02, -0.022), (0.028, 0), (0.02, 0.022), (0, 0.03)], None, (x, y, z + 0.262), 32).data.materials.append(emissive("bulb"))


def emissive(name):
    m, nt, b = material(name)
    b.inputs["Base Color"].default_value = (0.8, 0.8, 0.8, 1)
    b.inputs["Emission Color"].default_value = (1.0, 0.60, 0.26, 1)
    b.inputs["Emission Strength"].default_value = 0
    return m


def picture():
    """벽의 작은 그림. 형태 셋뿐인 추상화라 누구의 얼굴도, 글자도 없다."""
    x, z, w, h = 0.665, 1.285, 0.245, 0.325
    fr = MAT["leg"]
    y = 3.742
    for s, l in (((w + 0.03, 0.022, 0.015), (x, y, z + h / 2 + 0.0075)), ((w + 0.03, 0.022, 0.015), (x, y, z - h / 2 - 0.0075)),
                 ((0.015, 0.022, h), (x - w / 2 - 0.0075, y, z)), ((0.015, 0.022, h), (x + w / 2 + 0.0075, y, z))):
        box("pic_frame", s, l, fr, 0.002)
    box("pic_mat", (w, 0.004, h), (x, 3.747, z), flat("pic_paper", (0.72, 0.67, 0.58), 0.85), 0)
    def disc(r, px, pz, col, lift, squash=1.0):
        o = lathe("pic_shape", [(0, 0), (r, 0)], flat("pic_c%d" % lift, col, 0.8), (x + px, 3.7448 - lift * 0.0003, z + pz), 64, (math.radians(90), 0, 0))
        o.scale = (1, squash, 1)
    disc(0.062, -0.028, 0.045, CORAL, 1)
    disc(0.078, 0.030, -0.062, darker(INDIGO, 1.3), 2, 0.72)
    disc(0.024, 0.055, 0.088, BUTTER, 3)


def plant():
    """세로 화면 밖 왼쪽, 태블릿에서만 보이는 고무나무."""
    x, y = -1.22, 3.33
    lathe("pot", [(0, 0), (0.115, 0), (0.125, 0.01), (0.150, 0.27), (0.142, 0.275), (0.135, 0.25), (0, 0.25)], flat("pot", (0.52, 0.47, 0.40), 0.75), (x, y, 0), 64)
    leaf = flat("leaf", (0.018, 0.070, 0.028), 0.26, Coat_Weight=0.4)
    rnd = random.Random(11)
    for s in range(3):
        bx, by = x + rnd.uniform(-0.05, 0.05), y + rnd.uniform(-0.05, 0.05)
        tilt = rnd.uniform(-0.12, 0.12)
        tube(f"stem{s}", [(bx + tilt * t * 1.2, by + 0.02 * s, 0.24 + 1.15 * t) for t in (0, 0.3, 0.6, 1)], 0.0075, MAT["leg"])
        for k in range(8):
            t = 0.22 + 0.78 * k / 7
            a = k * 2.4 + s * 1.3
            L, W = rnd.uniform(0.20, 0.27), rnd.uniform(0.085, 0.11)
            vs, fs = [], []
            nu, nv = 12, 6
            for i in range(nu + 1):
                u = i / nu
                half = W / 2 * math.sin(math.pi * min(1, u * 0.96 + 0.02)) ** 0.75
                for j in range(nv + 1):
                    q = j / nv * 2 - 1
                    vs.append((u * L, q * half, 0.20 * L * math.sin(u * 2.2) - 0.55 * L * u * u + 0.16 * abs(q) * half))
            for i in range(nu):
                for j in range(nv):
                    fs.append((i * (nv + 1) + j, (i + 1) * (nv + 1) + j, (i + 1) * (nv + 1) + j + 1, i * (nv + 1) + j + 1))
            me = bpy.data.meshes.new("leaf")
            me.from_pydata(vs, [], fs)
            me.shade_smooth()
            o = link(me, "leaf", leaf, (bx + tilt * t * 1.2, by + 0.02 * s, 0.24 + 1.15 * t), (rnd.uniform(-0.3, 0.3), rnd.uniform(-0.5, -0.1), a))
            o.modifiers.new("t", "SOLIDIFY").thickness = 0.0012


def tote():
    """소파 앞에 기대 둔 천 가방. 입구가 열려 있다."""
    w, d, h, nx, nz = 0.31, 0.115, 0.30, 72, 30
    verts, faces = [], []
    for k in range(nz + 1):
        t = k / nz
        ww, dd = w * (1 + 0.07 * t), d * (1 - 0.18 * t)
        ring = rounded_rect(ww, dd, 0.032, 0, 17)
        for i, (px, py, _) in enumerate(ring):
            sag = 0.013 * noise.noise(Vector((px * 13, py * 13, t * 1.3))) * (0.25 + 0.75 * t) + 0.0035 * noise.noise(Vector((px * 34, py * 34, t * 3.2)))
            dip = -0.030 * max(0, t - 0.75) * 4 * (1 - (2 * px / ww) ** 2) * (1 if py < 0 else 0.35)
            verts.append((px + sag, py + sag * 1.6, t * h + dip))
    m = len(rounded_rect(1, 1, 0.1, 0, 17))
    for k in range(nz):
        for i in range(m):
            j = (i + 1) % m
            faces.append((k * m + i, k * m + j, (k + 1) * m + j, (k + 1) * m + i))
    faces.append(tuple(range(m))[::-1])
    me = bpy.data.meshes.new("tote")
    me.from_pydata(verts, [], faces)
    uv = me.uv_layers.new(name="UVMap")
    for l in me.loops:
        c = me.vertices[l.vertex_index].co
        uv.data[l.index].uv = (c.x + c.y, c.z)
    me.shade_smooth()
    loc, rot = TOTE
    o = link(me, "tote", MAT["canvas"], loc, rot)
    o.modifiers.new("t", "SOLIDIFY").thickness = 0.0028
    for side, lean in ((-1, -0.055), (1, 0.03)):
        pts = []
        for i in range(25):
            a = math.pi * i / 24
            pts.append((-0.072 * math.cos(a), side * d * 0.40 + lean * math.sin(a), h * 0.985 - 0.03 + 0.135 * math.sin(a) ** 0.8))
        s = tube(f"tote_strap{side}", pts, 0.0058, MAT["canvas"])
        s.parent = o


BELL = (0.0, 0.785, 0.36)
LAMP = (0.865, 3.30)
TOTE = ((0.415, 2.505, 0.012), (math.radians(-9), 0, math.radians(-14)))


def camera(name, loc, rot, fov, focus=None, fstop=2.8):
    c = bpy.data.cameras.new(name)
    c.sensor_fit = "VERTICAL"
    c.angle = math.radians(fov)
    c.clip_start = 0.004
    if focus:
        c.dof.use_dof = True
        c.dof.focus_distance = focus
        c.dof.aperture_fstop = fstop
    o = bpy.data.objects.new(name, c)
    S.collection.objects.link(o)
    o.location, o.rotation_euler = loc, rot
    return o


def home():
    room()
    sofa()
    side_table_and_lamp()
    picture()
    table()
    tote()
    plant()
    # 폰이 숨은 네 자리. 카메라에서는 몸체가 보이지 않고 새어 나오는 빛만 보인다.
    phone("hide_cushion", (SOFA_X - 0.215, 3.085, 0.492), (math.radians(12), 0, math.radians(24)))
    phone("hide_sofa", (0.10, 3.30, 0.044), (math.radians(76), math.radians(90), 0))
    phone("hide_tote", (TOTE[0][0] + 0.012, TOTE[0][1] + 0.012, 0.135), (math.radians(74), 0, math.radians(-14)))
    phone("hide_blanket", (SOFA_X - 0.40, 2.86, 0.490), (math.radians(8), math.radians(3), math.radians(52)))
    cushions()
    blanket()
    rug()
    S.camera = camera("cam_home", (0, 0, 0.85), (math.radians(75), 0, 0), 62)
    camera("cam_wall", (-0.25, 2.05, 1.52), (math.radians(94), 0, math.radians(3)), 62)


def den():
    """방석 위, 산호색 쿠션 밑. 위는 쿠션의 배, 아래는 벨벳 방석, 그 틈으로 벨이 놓인 탁자와 열린 문이 보인다."""
    room()
    for o in [o for o in bpy.data.objects if o.name.startswith("wall_front")]:
        bpy.data.objects.remove(o)
    fy, dx0, dx1, top = -1.35, 0.20, 0.98, 2.05
    box("wall_front_a", (3.2 + dx0, 0.1, 3.0), ((-3.2 + dx0) / 2, fy, 1.5), MAT["plaster"], 0)
    box("wall_front_b", (3.2 - dx1, 0.1, 3.0), ((3.2 + dx1) / 2, fy, 1.5), MAT["plaster"], 0)
    box("wall_front_c", (dx1 - dx0, 0.1, 3.0 - top), ((dx0 + dx1) / 2, fy, (3.0 + top) / 2), MAT["plaster"], 0)
    trim = flat("trim", (0.60, 0.56, 0.50), 0.5)
    for x in (dx0 - 0.03, dx1 + 0.03):
        box("trim", (0.06, 0.13, top + 0.06), (x, fy, (top + 0.06) / 2), trim, 0.006)
    box("door", (0.80, 0.04, top), (dx1 - 0.10, fy - 0.38, top / 2), trim, 0.006, (0, 0, math.radians(72)))
    box("hall_wall", (3, 0.05, 3), (0.5, fy - 1.5, 1.5), MAT["plaster"], 0)
    table()
    rug()
    side = MAT["indigo"]
    plump("den_seat", (1.5, 0.74, 0.20), (-0.2, 3.06, 0.366), side, 0.05, 0.016, 0.004, 21, voxel=0.010)
    c = pillow("den_coral", (0.60, 0.60), MAT["coral"], MAT["coral_pipe"], 3.0, 64, seed=8)
    c.location, c.rotation_euler = (-0.215, 3.035, 0.700), (math.radians(-9), math.radians(3), math.radians(6))
    b = pillow("den_butter", (0.44, 0.44), MAT["butter"], MAT["butter_pipe"], 3.2, 46, seed=2)
    b.location, b.rotation_euler = (0.085, 2.84, 0.635), (math.radians(12), math.radians(66), math.radians(24))
    S.camera = camera("cam_den", (-0.215, 3.00, 0.525), (math.radians(92), 0, math.radians(180 + 5)), 80, 0.9, 8)


def icon():
    """앱 아이콘: 산호색 천 위의 벨과, 그 뒤에서 켜진 폰. 굽기와 겹치기는 icon.py 가 한다."""
    n, prof = 40, []
    for i in range(n + 1):                              # 바닥에서 벽으로 둥글게 이어지는 천
        a = math.pi / 2 * i / n
        prof.append((0.55 + 0.35 * math.sin(a), 0.35 * (1 - math.cos(a))))
    pts = [(-1.2, 0.0)] + prof + [(0.90, 1.6)]
    me = bpy.data.meshes.new("cloth")
    me.from_pydata([(x, y, z) for y, z in pts for x in (-1.6, 1.6)], [], [(2 * k, 2 * k + 1, 2 * k + 3, 2 * k + 2) for k in range(len(pts) - 1)])
    me.shade_smooth()
    link(me, "cloth", MAT["coral"])
    bell(0.0, 0.0)
    b = phone("icon_phone", (0.018, 0.118, 0.1165), (0, 0, 0))
    b.scale = (1.45, 1.45, 1.45)
    b.rotation_euler = Euler((math.radians(86), math.radians(-11), 0), "XYZ")
    S.camera = camera("cam_icon", (0, -1.30, 0.40), (math.radians(77.6), 0, 0), 20.4)


{"home": home, "den": den, "icon": icon}[SCENE]()
bpy.ops.wm.save_as_mainfile(filepath=OUT, compress=True)
print("BUILT", SCENE, OUT, len(bpy.data.objects), "objects", sum(len(m.vertices) for m in bpy.data.meshes), "verts")
