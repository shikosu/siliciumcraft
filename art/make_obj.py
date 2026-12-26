"""Modèles OBJ de la dynamo et de l'ampoule, construits puis exportés par Blender.

Usage : blender --background --factory-startup --python art/make_obj.py
Ajouter « -- --blend » pour garder aussi art/<nom>.blend (non versionné) et
l'ouvrir à la main dans Blender.

Repères : tout est décrit en pixels Minecraft (x = est, y = haut, z = sud, avant
du bloc au nord). Blender a Z vers le haut, on y place donc le point (x, −z, y)
et l'export fait le chemin inverse. Les deux passages sont des rotations : le
sens des faces, donc les normales, est conservé.

L'export est écrit ici plutôt qu'avec l'exportateur OBJ de Blender, parce que
NeoForge n'accepte que des faces de 3 ou 4 sommets et lit des textures de la
forme « #nom » dans le .mtl.
"""
import math
import sys
from pathlib import Path

import bpy

sys.path.insert(0, str(Path(__file__).resolve().parent))
from common import ART_DIR, ASSETS_DIR, DYNAMO_REGIONS  # noqa: E402

PX = 1 / 16                 # un pixel de bloc, en blocs
UV_INSET_PX = 0.02          # retrait des UV, pour ne pas déborder sur la zone voisine
MODELS_DIR = ASSETS_DIR / "models/block"


class Part:
    """Pièce nommée : une liste de quads (positions en px, UV en px de texture)."""

    def __init__(self, name, texture_size):
        self.name = name
        self.size = texture_size
        self.faces = []

    def quad(self, corners, uvs):
        self.faces.append((corners, uvs))

    def mapped(self, corners, region):
        """Quad ou triangle plaqué sur une zone, coins (hg, bg, bd, hd)."""
        x, y, w, h = region
        d = UV_INSET_PX
        uvs = [(x + d, y + d), (x + d, y + h - d), (x + w - d, y + h - d), (x + w - d, y + d)]
        self.quad(corners, uvs[:len(corners)])

    def box(self, lo, hi, regions, turn=None):
        """Pavé ; regions associe une direction à une zone, les autres faces sont omises."""
        (x0, y0, z0), (x1, y1, z1) = lo, hi
        faces = {
            "up": [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)],
            "down": [(x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)],
            "north": [(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)],
            "south": [(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)],
            "west": [(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)],
            "east": [(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)],
        }
        for direction, region in regions.items():
            corners = faces[direction]
            self.mapped([turn(c) for c in corners] if turn else corners, region)

    def disc(self, center, radius, sides, z, region, towards_north=True, offset=0.0):
        """Disque perpendiculaire à z, découpé en quads (l'éventail partage un sommet)."""
        cx, cy = center
        x, y, w, h = region
        half = min(w, h) / 2 - UV_INSET_PX
        ring = []
        for i in range(sides):
            a = 2 * math.pi * (i + offset) / sides
            # Vu du nord, l'est est à gauche : u décroît avec x.
            u_dir = -math.cos(a) if towards_north else math.cos(a)
            scale = half / max(abs(math.cos(math.pi / sides)), 0.01)
            uv = (x + w / 2 + max(-half, min(half, u_dir * scale)),
                  y + h / 2 - max(-half, min(half, math.sin(a) * scale)))
            ring.append(((cx + radius * math.cos(a), cy + radius * math.sin(a), z), uv))
        if towards_north:
            ring.reverse()
        for i in range(1, sides - 1, 2):
            fan = [ring[0], ring[i], ring[i + 1]] + ([ring[i + 2]] if i + 2 < sides else [])
            self.quad([p for p, _ in fan], [uv for _, uv in fan])

    def tube(self, center, radius, sides, z0, z1, region, offset=0.0):
        """Flanc d'un cylindre d'axe z ; v = 0 côté nord."""
        cx, cy = center
        for i in range(sides):
            a0 = 2 * math.pi * (i + offset) / sides
            a1 = 2 * math.pi * (i + 1 + offset) / sides
            p0 = (cx + radius * math.cos(a0), cy + radius * math.sin(a0))
            p1 = (cx + radius * math.cos(a1), cy + radius * math.sin(a1))
            self.mapped([(*p0, z0), (*p0, z1), (*p1, z1), (*p1, z0)][::-1], region)



def ring_segment(part, center, r_in, r_out, a0, a1, z0, z1, regions, ends=None):
    """Un segment de couronne (axe z) : dehors, dedans, avant, arrière, et bouts."""
    cx, cy = center

    def at(radius, angle, z):
        return (cx + radius * math.cos(angle), cy + radius * math.sin(angle), z)

    # Dans le plan (x, y) vu du sud, les angles croissent en sens trigonométrique.
    part.mapped([at(r_out, a1, z0), at(r_out, a1, z1), at(r_out, a0, z1), at(r_out, a0, z0)], regions["outer"])
    part.mapped([at(r_in, a0, z0), at(r_in, a0, z1), at(r_in, a1, z1), at(r_in, a1, z0)], regions["inner"])
    part.mapped([at(r_out, a1, z1), at(r_in, a1, z1), at(r_in, a0, z1), at(r_out, a0, z1)], regions["face"])
    part.mapped([at(r_out, a0, z0), at(r_in, a0, z0), at(r_in, a1, z0), at(r_out, a1, z0)], regions["face"])
    if ends:
        part.mapped([at(r_out, a0, z1), at(r_in, a0, z1), at(r_in, a0, z0), at(r_out, a0, z0)], ends)
        part.mapped([at(r_out, a1, z0), at(r_in, a1, z0), at(r_in, a1, z1), at(r_out, a1, z1)], ends)


# -------------------------------------------------------------------------- dynamo

AXIS = (8, 8)                   # axe du rotor = centre du bloc, pratique pour l'animer
RING_SIDES = 12
CRANK_ANGLE_DEG = 140           # position au repos : poignée côté ouest, bien visible dans l'inventaire
CRANK_RADIUS_PX = 5.8


def dynamo_parts():
    region = DYNAMO_REGIONS
    size = (32, 32)

    frame = Part("frame", size)
    frame.box((1, 0, 3), (15, 2, 16), {
        "up": region["base_top"], "down": region["base_top"],
        **{d: region["base_side"] for d in ("north", "south", "east", "west")}})
    # Berceau sous le stator.
    frame.box((3, 2, 8.4), (13, 4, 12.6), {
        "up": region["cradle_face"], "north": region["cradle_face"], "south": region["cradle_face"],
        "east": region["cradle_side"], "west": region["cradle_side"]})
    # Palier avant : montant en trapèze, puis coussinet en laiton.
    z0, z1 = 5.4, 6.8
    foot, head = (4.5, 11.5), (6, 10)
    y0, y1 = 2, 9.5
    face, side = region["pillar_face"], region["pillar_side"]
    frame.mapped([(head[1], y1, z0), (foot[1], y0, z0), (foot[0], y0, z0), (head[0], y1, z0)], face)
    frame.mapped([(head[0], y1, z1), (foot[0], y0, z1), (foot[1], y0, z1), (head[1], y1, z1)], face)
    frame.mapped([(head[0], y1, z0), (foot[0], y0, z0), (foot[0], y0, z1), (head[0], y1, z1)], side)
    frame.mapped([(head[1], y1, z1), (foot[1], y0, z1), (foot[1], y0, z0), (head[1], y1, z0)], side)
    frame.mapped([(head[0], y1, z0), (head[0], y1, z1), (head[1], y1, z1), (head[1], y1, z0)], region["bearing_side"])
    frame.tube(AXIS, 1.9, 8, 4.8, 5.4, region["bearing_side"], offset=0.5)
    frame.disc(AXIS, 1.9, 8, 4.8, region["bearing_face"], offset=0.5)
    # Boîte à bornes arrière : la prise 6×6 est en face d'un câble.
    frame.box((4, 2, 14), (12, 12, 16), {
        "south": region["box_back"], "north": region["box_plain"], "up": region["box_top"],
        "east": region["box_side"], "west": region["box_side"]})

    stator, coils = Part("stator", size), Part("coils", size)
    step = 2 * math.pi / RING_SIDES
    flat = 1 / math.cos(step / 2)       # du rayon des plats au rayon des sommets
    for i in range(RING_SIDES):
        a0, a1 = (i - 0.5) * step, (i + 0.5) * step
        if i % 2 == 0:                  # une facette sur deux porte une bobine
            ring_segment(coils, AXIS, 3.4 * flat, 6.9 * flat, a0, a1, 7.4, 13.6,
                         {"outer": region["coil_outer"], "inner": region["coil_outer"], "face": region["coil_face"]},
                         ends=region["coil_face"])
        else:
            ring_segment(stator, AXIS, 4.2 * flat, 6.0 * flat, a0, a1, 8.0, 13.0,
                         {"outer": region["stator_outer"], "inner": region["stator_inner"],
                          "face": region["stator_face"]})

    rotor = Part("rotor", size)
    rotor.tube(AXIS, 2.7, 8, 7.2, 13.8, region["rotor_side"], offset=0.5)
    rotor.disc(AXIS, 2.7, 8, 7.2, region["rotor_face"], offset=0.5)

    crank = Part("crank", size)
    crank.tube(AXIS, 1.4, 8, 2.8, 4.8, region["hub_side"], offset=0.5)
    crank.disc(AXIS, 1.4, 8, 2.8, region["hub_face"], offset=0.5)
    angle = math.radians(CRANK_ANGLE_DEG)

    def turn(point):
        x, y, z = point
        dx, dy = x - AXIS[0], y - AXIS[1]
        return (AXIS[0] + dx * math.cos(angle) - dy * math.sin(angle),
                AXIS[1] + dx * math.sin(angle) + dy * math.cos(angle), z)

    reach = CRANK_RADIUS_PX + 1
    crank.box((8, 7, 3.4), (8 + reach, 9, 4.4), {
        "north": region["arm_face"], "south": region["arm_face"],
        "up": region["arm_edge"], "down": region["arm_edge"], "east": region["arm_edge"]}, turn)
    knob = turn((8 + CRANK_RADIUS_PX, 8, 0))[:2]
    crank.tube(knob, 1.1, 6, 0.0, 3.4, region["handle_side"])
    crank.disc(knob, 1.1, 6, 0.0, region["handle_face"])
    return [frame, stator, coils, rotor, crank]


# ------------------------------------------------------------------------- ampoule

# Profil de l'ampoule : (hauteur, rayon) en px, de la douille au sommet.
BULB_PROFILE = [(7.6, 2.4), (9.0, 3.4), (10.6, 4.2), (12.8, 4.2), (14.7, 3.1), (15.8, 1.4)]
BULB_SIDES = 8


def bulb_parts():
    glass = Part("glass", (16, 16))
    top, bottom = BULB_PROFILE[-1][0], BULB_PROFILE[0][0]
    d = UV_INSET_PX

    def v_of(y):
        return d + (16 - 2 * d) * (top - y) / (top - bottom)

    def at(radius, i, y):
        a = 2 * math.pi * (i + 0.5) / BULB_SIDES
        return (8 + radius * math.cos(a), y, 8 - radius * math.sin(a))

    for (y0, r0), (y1, r1) in zip(BULB_PROFILE, BULB_PROFILE[1:]):
        for i in range(BULB_SIDES):
            u0 = 4 * (i % 4)            # 4 px de texture par facette
            glass.quad([at(r1, i, y1), at(r0, i, y0), at(r0, i + 1, y0), at(r1, i + 1, y1)],
                       [(u0 + d, v_of(y1)), (u0 + d, v_of(y0)), (u0 + 4 - d, v_of(y0)), (u0 + 4 - d, v_of(y1))])
    cap = [at(BULB_PROFILE[-1][1], i, top) for i in range(BULB_SIDES)]
    for i in range(1, BULB_SIDES - 1, 2):
        glass.quad([cap[0], cap[i], cap[i + 1], cap[i + 2]], [(3, 3), (3, 4), (4, 4), (4, 3)])
    return [glass]


# ------------------------------------------------------------------ Blender et export

def to_blender(p):
    return (p[0] * PX, -p[2] * PX, p[1] * PX)


def from_blender(p):
    return (p[0], p[2], -p[1])


def build_object(part, material):
    vertices, faces, uvs = [], [], []
    index = {}
    for corners, face_uvs in part.faces:
        loop = []
        for corner in corners:
            key = tuple(round(c, 5) for c in corner)
            if key not in index:
                index[key] = len(vertices)
                vertices.append(to_blender(corner))
            loop.append(index[key])
        assert len(set(loop)) == len(loop), f"{part.name} : face dégénérée"
        faces.append(loop)
        uvs += [(u / part.size[0], 1 - v / part.size[1]) for u, v in face_uvs]
    mesh = bpy.data.meshes.new(part.name)
    mesh.from_pydata(vertices, [], faces)
    layer = mesh.uv_layers.new(name="UVMap")
    for loop_uv, uv in zip(layer.data, uvs):
        loop_uv.uv = uv
    mesh.materials.append(material)
    mesh.update()
    assert not mesh.validate(verbose=True, clean_customdata=False), f"{part.name} : maillage corrigé par Blender"
    obj = bpy.data.objects.new(part.name, mesh)
    bpy.context.collection.objects.link(obj)
    return obj


def fmt(value):
    text = f"{value:.5f}".rstrip("0").rstrip(".")
    return "0" if text in ("-0", "") else text


def export(name, objects, material, texture_key, comment, extra_materials=()):
    lines = [f"# {comment}", "# Fichier produit par art/make_obj.py : ne pas modifier à la main.",
             f"mtllib {name}.mtl"]
    counts = {"v": 0, "vt": 0, "vn": 0}
    triangles = 0
    for obj in objects:
        mesh = obj.data
        lines += [f"o {obj.name}"]
        lines += ["v " + " ".join(fmt(c) for c in from_blender(v.co)) for v in mesh.vertices]
        seen = {}
        for loop_uv in mesh.uv_layers["UVMap"].data:
            seen.setdefault((fmt(loop_uv.uv[0]), fmt(loop_uv.uv[1])), len(seen))
        lines += [f"vt {u} {v}" for u, v in seen]
        lines += ["vn " + " ".join(fmt(c) for c in from_blender(p.normal)) for p in mesh.polygons]
        lines += [f"usemtl {material}"]
        for n, polygon in enumerate(mesh.polygons):
            corners = []
            for loop in polygon.loop_indices:
                uv = mesh.uv_layers["UVMap"].data[loop].uv
                corners.append("/".join(str(k) for k in (
                    counts["v"] + mesh.loops[loop].vertex_index + 1,
                    counts["vt"] + seen[(fmt(uv[0]), fmt(uv[1]))] + 1,
                    counts["vn"] + n + 1)))
            lines.append("f " + " ".join(corners))
            triangles += len(corners) - 2
        counts["v"] += len(mesh.vertices)
        counts["vt"] += len(seen)
        counts["vn"] += len(mesh.polygons)
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    (MODELS_DIR / f"{name}.obj").write_text("\n".join(lines) + "\n", encoding="utf-8")
    for suffix, ambient in (("", 0), *extra_materials):
        (MODELS_DIR / f"{name}{suffix}.mtl").write_text(
            "# Ka : 0 = éclairé par le jeu, 1 = émissif (règle « emissive_ambient » de NeoForge)\n"
            f"newmtl {material}\nKa {ambient} {ambient} {ambient}\nKd 1 1 1\nmap_Kd #{texture_key}\n",
            encoding="utf-8")
    print(f"[make_obj] {name} : {triangles} triangles")


def build(name, parts, material, comment, keep_blend, extra_materials=()):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    blender_material = bpy.data.materials.new(material)
    objects = [build_object(part, blender_material) for part in parts]
    export(name, objects, material, material, comment, extra_materials)
    if keep_blend:
        bpy.ops.wm.save_as_mainfile(filepath=str(ART_DIR / f"{name}.blend"), check_existing=False)


def main():
    keep_blend = "--blend" in sys.argv
    build("hand_crank_dynamo", dynamo_parts(), "dynamo", "Dynamo à manivelle, avant au nord (z = 0)", keep_blend)
    build("lamp_bulb", bulb_parts(), "glass", "Ampoule de la lampe", keep_blend, extra_materials=(("_lit", 1),))


if __name__ == "__main__":
    main()
