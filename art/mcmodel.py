"""Lecture des modèles de blocs comme le fait Minecraft 1.21.1 / NeoForge 21.1.

Reconstruit, à partir des vrais fichiers JSON et OBJ du mod, la liste des quads
que le jeu dessinera. Sert à la fois à l'aperçu Blender et à la validation.
Règles reprises des sources : FaceInfo (ordre des sommets), BlockFaceUV
(rotation des UV), FaceBakery (rotation d'élément), BlockModelRotation (x/y du
blockstate), ObjModel et CompositeModel (chargeurs neoforge:obj et
neoforge:composite).

Repère Minecraft : x = est, y = haut, z = sud ; un bloc occupe [0, 1]³.
"""
import json
import math
from dataclasses import dataclass, field

from common import ASSETS_DIR

NAMESPACE = "siliciumcraft"

# Sommets de chaque face, dans l'ordre de FaceInfo ; 0 = borne min, 1 = borne max.
FACE_VERTICES = {
    "down": ((0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1)),
    "up": ((0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)),
    "north": ((1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)),
    "south": ((0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)),
    "west": ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)),
    "east": ((1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0)),
}
NORMALS = {
    "down": (0, -1, 0), "up": (0, 1, 0), "north": (0, 0, -1),
    "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0),
}
# Ombrage directionnel de Minecraft (ClientLevel.getShade, dimension normale).
SHADE = {"down": 0.5, "up": 1.0, "north": 0.8, "south": 0.8, "west": 0.6, "east": 0.6}


@dataclass
class Quad:
    pos: list            # 4 sommets (x, y, z) en blocs
    uv: list             # 4 couples (u, v) dans [0, 1], v vers le bas
    texture: str         # identifiant « namespace:block/nom »
    render_type: str
    shade: bool = True   # False : face non ombrée (émissive)
    cullface: str = None


@dataclass
class Model:
    """Modèle dont la chaîne de parents a été résolue."""
    name: str
    textures: dict = field(default_factory=dict)
    display: dict = field(default_factory=dict)
    elements: list = None
    loader: dict = None
    render_type: str = None
    parents: list = field(default_factory=list)


def split_id(identifier):
    namespace, _, path = identifier.rpartition(":")
    return namespace or "minecraft", path


def asset_path(identifier, folder, suffix):
    namespace, path = split_id(identifier)
    assert namespace == NAMESPACE, f"{identifier} n'est pas dans les ressources du mod"
    return ASSETS_DIR / folder / f"{path}{suffix}"


def load_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def resolve_model(data, name):
    """Fusionne un modèle JSON avec ses parents (l'enfant l'emporte)."""
    model = Model(name)
    while data is not None:
        for key, value in data.get("textures", {}).items():
            model.textures.setdefault(key, value)
        for key, value in data.get("display", {}).items():
            model.display.setdefault(key, value)
        if model.elements is None and "elements" in data:
            model.elements = data["elements"]
        if model.loader is None and "loader" in data:
            model.loader = data
        model.render_type = model.render_type or data.get("render_type")
        parent = data.get("parent")
        data = None
        if parent:
            model.parents.append(parent)
            if split_id(parent)[0] == NAMESPACE:
                data = load_json(asset_path(parent, "models", ".json"))
    return model


def load_model(identifier):
    return resolve_model(load_json(asset_path(identifier, "models", ".json")), identifier)


def texture_of(model, reference):
    """Suit les références « #nom » jusqu'à un identifiant de texture."""
    seen = set()
    while reference.startswith("#"):
        assert reference not in seen, f"{model.name} : référence circulaire {reference}"
        seen.add(reference)
        assert reference[1:] in model.textures, f"{model.name} : texture {reference} non définie"
        reference = model.textures[reference[1:]]
    return reference


def rotate(point, axis, degrees, origin=(0.5, 0.5, 0.5), scale=1.0):
    """Rotation directe (main droite) autour d'un axe, avec étirement transversal."""
    a = math.radians(degrees)
    c, s = math.cos(a), math.sin(a)
    x, y, z = (p - o for p, o in zip(point, origin))
    if axis == "x":
        x, y, z = x, (c * y - s * z) * scale, (s * y + c * z) * scale
    elif axis == "y":
        x, y, z = (c * x + s * z) * scale, y, (-s * x + c * z) * scale
    else:
        x, y, z = (c * x - s * y) * scale, (s * x + c * y) * scale, z
    return tuple(p + o for p, o in zip((x, y, z), origin))


def normal_of(pos):
    a, b, c = pos[0], pos[1], pos[2]
    u = [b[i] - a[i] for i in range(3)]
    v = [c[i] - a[i] for i in range(3)]
    n = (u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0])
    length = math.sqrt(sum(k * k for k in n)) or 1.0
    return tuple(k / length for k in n)


def nearest_direction(normal):
    return max(NORMALS, key=lambda d: sum(a * b for a, b in zip(NORMALS[d], normal)))


def _element_quads(model):
    for element in model.elements:
        lo = [c / 16 for c in element["from"]]
        hi = [c / 16 for c in element["to"]]
        rotation = element.get("rotation")
        shade = element.get("shade", True)
        for direction, face in element["faces"].items():
            pos = [tuple((lo, hi)[v[i]][i] for i in range(3)) for v in FACE_VERTICES[direction]]
            if rotation:
                angle = rotation["angle"]
                stretch = 1 / math.cos(math.radians(abs(angle))) if rotation.get("rescale") else 1.0
                origin = [c / 16 for c in rotation["origin"]]
                pos = [rotate(p, rotation["axis"], angle, origin, stretch) for p in pos]
            u0, v0, u1, v1 = face["uv"]
            uv = []
            for i in range(4):
                k = (i + face.get("rotation", 0) // 90) % 4
                uv.append(((u0 if k in (0, 1) else u1) / 16, (v0 if k in (0, 3) else v1) / 16))
            yield Quad(pos, uv, texture_of(model, face["texture"]),
                       model.render_type or "minecraft:solid", shade, face.get("cullface"))


def parse_mtl(path):
    materials, current = {}, None
    for line in path.read_text(encoding="utf-8").splitlines():
        parts = line.split()
        if not parts or line.startswith("#"):
            continue
        if parts[0] == "newmtl":
            current = materials[" ".join(parts[1:])] = {"Ka": (0.0, 0.0, 0.0)}
        elif parts[0] == "Ka":
            current["Ka"] = tuple(float(v) for v in parts[1:4])
        elif parts[0] == "map_Kd":
            current["map_Kd"] = parts[-1]
    return materials


def _obj_quads(model):
    data = model.loader
    obj_path = asset_path(data["model"], "", "")
    flip_v = data.get("flip_v", False)
    positions, texcoords, materials, material = [], [], {}, None
    if "mtl_override" in data:
        materials = parse_mtl(asset_path(data["mtl_override"], "", ""))
    for line in obj_path.read_text(encoding="utf-8").splitlines():
        parts = line.split()
        if not parts or line.startswith("#"):
            continue
        if parts[0] == "mtllib" and "mtl_override" not in data:
            materials = parse_mtl(obj_path.parent / parts[1])
        elif parts[0] == "usemtl":
            material = materials[" ".join(parts[1:])]
        elif parts[0] == "v":
            positions.append(tuple(float(v) for v in parts[1:4]))
        elif parts[0] == "vt":
            texcoords.append((float(parts[1]), float(parts[2])))
        elif parts[0] == "f":
            corners = [part.split("/") for part in parts[1:]]
            assert len(corners) in (3, 4), f"{obj_path.name} : face à {len(corners)} sommets"
            corners += corners[-1:] * (4 - len(corners))  # triangle = quad dégénéré
            pos = [positions[int(c[0]) - 1] for c in corners]
            uv = [texcoords[int(c[1]) - 1] for c in corners]
            if flip_v:
                uv = [(u, 1 - v) for u, v in uv]
            emissive = data.get("emissive_ambient", True) and sum(material["Ka"]) > 0
            yield Quad(pos, uv, texture_of(model, material["map_Kd"]),
                       model.render_type or "minecraft:solid",
                       data.get("shade_quads", True) and not emissive)


def model_quads(model):
    """Tous les quads d'un modèle résolu, sans rotation de blockstate."""
    if model.loader:
        loader = model.loader["loader"]
        if loader == "neoforge:obj":
            return list(_obj_quads(model))
        if loader == "neoforge:composite":
            quads = []
            for name, child in model.loader["children"].items():
                quads += model_quads(resolve_model(child, f"{model.name}#{name}"))
            return quads
        raise ValueError(f"{model.name} : chargeur inconnu {loader}")
    return list(_element_quads(model)) if model.elements else []


def variant_quads(variant):
    """Quads d'une entrée de blockstate {model, x, y}. L'ordre est x puis y."""
    quads = model_quads(load_model(variant["model"]))
    for quad in quads:
        for axis in ("x", "y"):
            if variant.get(axis):
                quad.pos = [rotate(p, axis, -variant[axis]) for p in quad.pos]
    return quads


def _matches(condition, state):
    if "OR" in condition:
        return any(_matches(c, state) for c in condition["OR"])
    if "AND" in condition:
        return all(_matches(c, state) for c in condition["AND"])
    return all(state[key] in str(value).split("|") for key, value in condition.items())


def state_variants(block, state):
    """Liste des entrées {model, x, y} choisies pour un état donné."""
    data = load_json(ASSETS_DIR / "blockstates" / f"{block}.json")
    if "multipart" in data:
        return [part["apply"] for part in data["multipart"]
                if "when" not in part or _matches(part["when"], state)]
    found = []
    for key, variant in data["variants"].items():
        wanted = dict(pair.split("=") for pair in key.split(",") if pair)
        if all(state[k] == v for k, v in wanted.items()):
            found.append(variant)
    return found


def state_quads(block, state):
    return [quad for variant in state_variants(block, state) for quad in variant_quads(variant)]
