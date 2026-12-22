"""Rendus de contrôle des blocs, à partir des fichiers réels du mod.

Usage : blender --background --factory-startup --python art/preview_blocks.py -- DOSSIER_TEMPORAIRE
Puis    python3 art/preview_sheets.py DOSSIER_TEMPORAIRE

mcmodel.py relit les JSON, OBJ, MTL et blockstates comme le jeu ; Blender ne
fait que dessiner les quads obtenus. Choix faits pour coller à Minecraft :
textures en filtrage « Closest », faces arrière éliminées (une face à l'envers
se voit donc comme un trou), ombrage directionnel 1 / 0,8 / 0,6 / 0,5 et calcul
des couleurs sans correction gamma (vue « Raw »). L'occlusion ambiante et la
lumière des blocs voisins ne sont pas simulées.
"""
import math
import sys
from pathlib import Path

import bpy
from mathutils import Vector

sys.path.insert(0, str(Path(__file__).resolve().parent))
import mcmodel  # noqa: E402

RESOLUTION = 400
BACKGROUND = (0.50, 0.58, 0.66)
FLOOR = ((0.42, 0.45, 0.42), (0.46, 0.49, 0.46))
DIRECTIONS = ("north", "east", "south", "west", "up", "down")


def to_blender(p):
    return (p[0], -p[2], p[1])


def make_material(texture, render_type):
    key = f"{texture}|{render_type}"
    if key in bpy.data.materials:
        return bpy.data.materials[key]
    material = bpy.data.materials.new(key)
    material.use_backface_culling = True
    material.use_nodes = True
    nodes, links = material.node_tree.nodes, material.node_tree.links
    nodes.clear()
    output = nodes.new("ShaderNodeOutputMaterial")
    emission = nodes.new("ShaderNodeEmission")
    shade = nodes.new("ShaderNodeAttribute")
    shade.attribute_name = "shade"
    if texture is None:                       # sol uni
        links.new(shade.outputs["Color"], emission.inputs["Color"])
        links.new(emission.outputs[0], output.inputs["Surface"])
        return material
    image = nodes.new("ShaderNodeTexImage")
    image.image = bpy.data.images.load(str(mcmodel.asset_path(texture, "textures", ".png")), check_existing=True)
    image.image.colorspace_settings.name = "Non-Color"
    image.image.alpha_mode = "CHANNEL_PACKED"
    image.interpolation = "Closest"
    image.extension = "EXTEND"
    multiply = nodes.new("ShaderNodeVectorMath")
    multiply.operation = "MULTIPLY"
    links.new(image.outputs["Color"], multiply.inputs[0])
    links.new(shade.outputs["Color"], multiply.inputs[1])
    links.new(multiply.outputs[0], emission.inputs["Color"])
    if render_type.endswith("solid"):
        links.new(emission.outputs[0], output.inputs["Surface"])
        return material
    transparent = nodes.new("ShaderNodeBsdfTransparent")
    mix = nodes.new("ShaderNodeMixShader")
    alpha = image.outputs["Alpha"]
    if "cutout" in render_type:
        threshold = nodes.new("ShaderNodeMath")
        threshold.operation = "GREATER_THAN"
        threshold.inputs[1].default_value = 0.1
        links.new(alpha, threshold.inputs[0])
        alpha = threshold.outputs[0]
    else:
        material.surface_render_method = "BLENDED"
    links.new(alpha, mix.inputs[0])
    links.new(transparent.outputs[0], mix.inputs[1])
    links.new(emission.outputs[0], mix.inputs[2])
    links.new(mix.outputs[0], output.inputs["Surface"])
    return material


def add_quads(name, quads, transform=lambda p: p, colors=None):
    """Un objet par (texture, render_type), pour que le verre soit trié après le reste."""
    groups = {}
    for i, quad in enumerate(quads):
        groups.setdefault((quad.texture, quad.render_type), []).append((i, quad))
    for (texture, render_type), members in groups.items():
        vertices, faces, uvs, shades = [], [], [], []
        for i, quad in members:
            pos, uv = quad.pos, quad.uv
            if pos[3] == pos[2]:
                pos, uv = pos[:3], uv[:3]
            normal = mcmodel.normal_of(pos)
            level = mcmodel.SHADE[mcmodel.nearest_direction(normal)] if quad.shade else 1.0
            color = [c * level for c in (colors[i] if colors else (1, 1, 1))]
            faces.append(list(range(len(vertices), len(vertices) + len(pos))))
            vertices += [to_blender(transform(p)) for p in pos]
            uvs += [(u, 1 - v) for u, v in uv]
            shades += [(*color, 1.0)] * len(pos)
        mesh = bpy.data.meshes.new(name)
        mesh.from_pydata(vertices, [], faces)
        uv_layer = mesh.uv_layers.new(name="UVMap")
        attribute = mesh.attributes.new("shade", "FLOAT_COLOR", "CORNER")
        for k in range(len(uvs)):
            uv_layer.data[k].uv = uvs[k]
            attribute.data[k].color = shades[k]
        mesh.materials.append(make_material(texture, render_type))
        bpy.context.collection.objects.link(bpy.data.objects.new(name, mesh))


def clear():
    for obj in list(bpy.data.objects):
        bpy.data.objects.remove(obj, do_unlink=True)


def render(path, camera_location, target, ortho=None, lens=50, size=(RESOLUTION, RESOLUTION)):
    scene = bpy.context.scene
    camera_data = bpy.data.cameras.new("camera")
    camera = bpy.data.objects.new("camera", camera_data)
    scene.collection.objects.link(camera)
    camera_data.clip_start = 0.01
    if ortho:
        camera_data.type, camera_data.ortho_scale = "ORTHO", ortho
    else:
        camera_data.lens = lens
    location, look_at = Vector(to_blender(camera_location)), Vector(to_blender(target))
    camera.location = location
    camera.rotation_euler = (look_at - location).to_track_quat("-Z", "Y").to_euler()
    scene.camera = camera
    scene.render.resolution_x, scene.render.resolution_y = size
    scene.render.filepath = str(path)
    bpy.ops.render.render(write_still=True)


def setup():
    scene = bpy.context.scene
    scene.render.engine = "BLENDER_EEVEE"
    scene.eevee.taa_render_samples = 16
    scene.render.dither_intensity = 0           # sinon un bruit gonfle les PNG
    scene.view_settings.view_transform = "Raw"
    scene.render.image_settings.file_format = "PNG"
    scene.render.image_settings.color_mode = "RGB"
    world = bpy.data.worlds.new("fond")
    scene.world = world
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs["Color"].default_value = (*BACKGROUND, 1)


def cable_state(*connected):
    return {d: "true" if d in connected else "false" for d in DIRECTIONS}


def floor(x0, x1, z0, z1):
    quads, colors = [], []
    for x in range(x0, x1):
        for z in range(z0, z1):
            quads.append(mcmodel.Quad([(x, 0, z), (x, 0, z + 1), (x + 1, 0, z + 1), (x + 1, 0, z)],
                                      [(0, 0)] * 4, None, "minecraft:solid"))
            colors.append(FLOOR[(x + z) % 2])
    add_quads("sol", quads, colors=colors)


def place(block, state, x, y, z):
    add_quads(block, mcmodel.state_quads(block, state), lambda p: (p[0] + x, p[1] + y, p[2] + z))


def shoot_block(out, label, block, state):
    clear()
    add_quads(block, mcmodel.state_quads(block, state))
    center = (0.5, 0.45, 0.5)
    render(out / f"{label}__avant.png", (-0.75, 1.75, -1.75), center, lens=62)
    render(out / f"{label}__arriere.png", (1.75, 1.75, 2.75), center, lens=62)


def shoot_gui(out, label, item):
    """Item tel qu'affiché dans l'inventaire : transformation « gui » du modèle."""
    clear()
    model = mcmodel.load_model(f"siliciumcraft:item/{item}")
    gui = model.display.get("gui", {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625] * 3})

    def transform(p):
        p = tuple((c - 0.5) * s for c, s in zip(p, gui["scale"]))
        for axis, angle in reversed(list(zip("xyz", gui["rotation"]))):
            p = mcmodel.rotate(p, axis, angle, origin=(0, 0, 0))
        return tuple(c + t / 16 for c, t in zip(p, gui["translation"]))

    add_quads(item, mcmodel.model_quads(model), transform)
    render(out / f"{label}__inventaire.png", (0, 0, 5), (0, 0, 0), ortho=1.0)


def shoot_scene(out):
    """Petit réseau : dynamo → câbles → lampes, avec les deux convertisseurs."""
    clear()
    floor(-1, 7, -1, 5)
    place("hand_crank_dynamo", {"facing": "north"}, 0, 0, 1)
    place("copper_cable", cable_state("north", "east"), 0, 0, 2)
    place("copper_cable", cable_state("west", "east"), 1, 0, 2)
    place("copper_cable", cable_state("west", "east", "north", "south"), 2, 0, 2)
    place("lamp", {"lit": "true"}, 2, 0, 1)
    place("lamp", {"lit": "false"}, 2, 0, 3)
    place("copper_cable", cable_state("west", "east"), 3, 0, 2)
    place("copper_cable", cable_state("west", "up", "north"), 4, 0, 2)
    place("copper_cable", cable_state("down", "up"), 4, 1, 2)
    place("copper_cable", cable_state("down"), 4, 2, 2)
    place("fe_to_grid_converter", {"facing": "south"}, 4, 0, 1)
    place("grid_to_fe_converter", {"facing": "north"}, 5, 0, 1)
    place("hand_crank_dynamo", {"facing": "west"}, 0, 0, 3)
    place("grid_to_fe_converter", {"facing": "west"}, 5, 0, 3)
    place("fe_to_grid_converter", {"facing": "west"}, 4, 0, 3)
    render(out / "scene.png", (-1.6, 4.2, -4.2), (2.7, 0.3, 1.9), lens=42, size=(1100, 620))
    render(out / "scene_dos.png", (7.4, 4.2, 7.6), (2.7, 0.3, 1.9), lens=42, size=(1100, 620))


def shoot_scene_phase2(out):
    """Établi et banc de test, avec quelques blocs de la phase 1 pour l'échelle."""
    clear()
    floor(-1, 5, -1, 4)
    place("electronic_workbench", {"facing": "north"}, 2, 0, 1)
    place("test_bench", {"facing": "north"}, 1, 0, 1)
    place("lamp", {"lit": "true"}, 3, 0, 1)
    place("hand_crank_dynamo", {"facing": "north"}, 0, 0, 1)
    render(out / "scene_phase2.png", (1.0, 2.9, -3.6), (2.0, 0.35, 1.4), lens=48, size=(1100, 620))


def shoot_scene_phase3(out):
    """Les trois établis côte à côte ; de face, +x est à gauche."""
    clear()
    floor(-1, 5, -1, 4)
    for x, block in ((2, "electronic_workbench"), (1, "test_bench"), (0, "logic_workbench")):
        place(block, {"facing": "north"}, x, 0, 1)
    render(out / "scene_phase3.png", (1.5, 2.9, -2.8), (1.5, 0.45, 1.4), lens=48, size=(1100, 620))


def shoot_front(out, label, block, state=None):
    """Vue de face à plat, pour juger la façade au pixel près."""
    clear()
    add_quads(block, mcmodel.state_quads(block, state or {"facing": "north"}))
    render(out / f"{label}__face.png", (0.5, 0.5, -3), (0.5, 0.5, 0.5), ortho=1.15)


MACHINES = ("laminating_press", "etching_station", "cnc_drill", "soldering_station")
BUSES = ("signal_cable", "bus_cable_8", "bus_cable_16", "bus_cable_32")


def shoot_phase4(out):
    """Vues de chaque bloc de la phase 4 (éteint, allumé, dos) et scène d'ensemble."""
    for block in ("pcb", *MACHINES):
        for label, lit in ((block, "false"), (f"{block}_lit", "true")):
            shoot_block(out, label, block, {"facing": "north", "lit": lit})
        shoot_front(out, block, block, {"facing": "north", "lit": "true"})
        shoot_gui(out, block, block)
    for cable in BUSES:
        for label, connected in (("droit", ("north", "south")), ("complet", DIRECTIONS)):
            shoot_block(out, f"{cable}_{label}", cable, cable_state(*connected))
        shoot_gui(out, cable, cable)

    clear()
    floor(-2, 6, -1, 6)
    # Au fond les machines, au milieu les cartes et le bus en angle, devant les quatre largeurs.
    # De face, +x est à gauche.
    for x, machine, lit in ((3.9, "laminating_press", "true"), (2.6, "etching_station", "true"),
                            (1.3, "cnc_drill", "false"), (0, "soldering_station", "true")):
        place(machine, {"facing": "north", "lit": lit}, x, 0, 3.2)
    place("pcb", {"facing": "north", "lit": "true"}, 3.6, 0, 1.4)
    place("pcb", {"facing": "north", "lit": "false"}, 2.3, 0, 1.4)
    place("bus_cable_8", cable_state("east", "north"), -1.4, 0, 1.4)
    place("bus_cable_8", cable_state("west", "up"), -0.4, 0, 1.4)
    place("bus_cable_8", cable_state("down"), -0.4, 1, 1.4)
    for x, cable in zip((3.9, 2.6, 1.3, 0), BUSES):
        place(cable, cable_state("north", "south"), x, 0, -0.1)
    place("copper_cable", cable_state("west", "east"), -1.3, 0, 3.2)
    render(out / "scene_phase4.png", (0.75, 4.6, -4.0), (1.95, 0.2, 1.8), lens=36, size=(1100, 720))


def main():
    out = Path(sys.argv[sys.argv.index("--") + 1])
    out.mkdir(parents=True, exist_ok=True)
    setup()
    for block in ("hand_crank_dynamo", "fe_to_grid_converter", "grid_to_fe_converter"):
        shoot_block(out, block, block, {"facing": "north"})
        shoot_gui(out, block, block)
    for lit in ("false", "true"):
        label = "lamp_lit" if lit == "true" else "lamp"
        shoot_block(out, label, "lamp", {"lit": lit})
    shoot_gui(out, "lamp", "lamp")
    for label, connected in (("copper_cable_droit", ("north", "south")), ("copper_cable_angle", ("north", "west")),
                             ("copper_cable_complet", DIRECTIONS), ("copper_cable_isole", ())):
        shoot_block(out, label, "copper_cable", cable_state(*connected))
    shoot_gui(out, "copper_cable", "copper_cable")
    shoot_scene(out)
    for block in ("electronic_workbench", "test_bench", "logic_workbench"):
        shoot_block(out, block, block, {"facing": "north"})
        shoot_front(out, block, block)
        shoot_gui(out, block, block)
    shoot_scene_phase2(out)
    shoot_scene_phase3(out)
    shoot_phase4(out)


if __name__ == "__main__":
    main()
