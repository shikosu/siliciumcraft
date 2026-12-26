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
        # Texture animée : l'aperçu montre la première vignette.
        frames = 1
        if texture and mcmodel.asset_path(texture, "textures", ".png.mcmeta").is_file():
            image = bpy.data.images.load(str(mcmodel.asset_path(texture, "textures", ".png")), check_existing=True)
            frames = image.size[1] // image.size[0]
        for i, quad in members:
            pos, uv = quad.pos, [(u, v / frames) for u, v in quad.uv]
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


PHASE5 = ("diffusion_furnace", "arc_furnace", "crystal_puller", "wafer_saw", "contact_aligner",
          "wafer_stepper", "excimer_scanner", "process_station", "chip_tester", "combustion_generator",
          "clean_room_filter")


def humanoid_quads():
    """Mannequin du modèle d'armure humanoïde, habillé des deux calques 64×32."""
    quads = []

    def part(layer, lo, size, u, v, grow, mirror=False):
        w, h, d = size
        x0, y0, z0 = (c - grow for c in lo)
        x1, y1, z1 = (c + s + grow for c, s in zip(lo, size))
        zones = {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "west": (u, v + d, d, h),
                 "north": (u + d, v + d, w, h), "east": (u + d + w, v + d, d, h),
                 "south": (u + 2 * d + w, v + d, w, h)}
        for direction, (a, b, width, height) in zones.items():
            pos = [tuple(((x0, y0, z0), (x1, y1, z1))[k[i]][i] / 16 for i in range(3))
                   for k in mcmodel.FACE_VERTICES[direction]]
            left, right = (a + width, a) if mirror else (a, a + width)
            corners = [(left, b), (left, b + height), (right, b + height), (right, b)]
            quads.append(mcmodel.Quad(pos, [(cu / 64, cv / 32) for cu, cv in corners],
                                      f"siliciumcraft:models/armor/clean_suit_layer_{layer}", "minecraft:cutout"))

    part(1, (4, 24, 4), (8, 8, 8), 0, 0, 0.6)                       # cagoule
    part(1, (4, 12, 6), (8, 12, 4), 16, 16, 0.6)                    # veste
    part(2, (4, 12, 6), (8, 12, 4), 16, 16, 0.25)                   # taille
    for x, mirror in ((0, False), (12, True)):
        part(1, (x, 12, 6), (4, 12, 4), 40, 16, 0.6, mirror)        # manches
    for x, mirror in ((4, False), (8, True)):
        part(2, (x, 0, 6), (4, 12, 4), 0, 16, 0.3, mirror)          # pantalon
        part(1, (x, 0, 6), (4, 12, 4), 0, 16, 0.6, mirror)          # surbottes
    return quads


def shoot_armor(out):
    for label, location in (("avant", (-1.6, 1.9, -3.2)), ("arriere", (2.6, 1.9, 3.4))):
        clear()
        add_quads("combinaison", humanoid_quads())
        render(out / f"clean_suit__{label}.png", location, (0.5, 1.0, 0.5), lens=62)


def shoot_phase5(out):
    for block in PHASE5:
        for label, lit in ((block, "false"), (f"{block}_lit", "true")):
            shoot_block(out, label, block, {"facing": "north", "lit": lit})
            shoot_front(out, label, block, {"facing": "north", "lit": lit})
        shoot_gui(out, block, block)
    # Le caisson se regarde d'en bas : c'est un bloc de plafond.
    for label, lit in (("clean_room_filter", "false"), ("clean_room_filter_lit", "true")):
        clear()
        add_quads(label, mcmodel.state_quads("clean_room_filter", {"facing": "north", "lit": lit}))
        render(out / f"{label}__dessous.png", (-0.75, -1.1, -1.75), (0.5, 0.45, 0.5), lens=62)
    shoot_armor(out)
    # Toute la chaîne vue d'un joueur : les machines de dos à un mur imaginaire.
    for name, lit in (("scene_phase5", "false"), ("scene_phase5_lit", "true")):
        clear()
        floor(-2, 8, -1, 5)
        for i, block in enumerate(PHASE5[:9]):
            x, z = (6 - 1.5 * i, 2.6) if i < 5 else (5.25 - 1.5 * (i - 5), 0.6)
            place(block, {"facing": "north", "lit": lit}, x, 0, z)
        place("combustion_generator", {"facing": "north", "lit": lit}, -1.5, 0, 0.6)
        place("clean_room_filter", {"facing": "north", "lit": lit}, -1.5, 1.6, 2.6)
        render(out / f"{name}.png", (2.6, 5.2, -6.2), (2.5, 0.3, 1.8), lens=36, size=(1200, 700))


PHASE6 = ("chassis", "terminal", "rom_burner", "certification_bench")


def shoot_phase6(out):
    """Chaque bloc éteint et allumé sous deux angles, puis deux scènes d'ensemble."""
    for block in PHASE6:
        for label, lit in ((block, "false"), (f"{block}_lit", "true")):
            shoot_block(out, label, block, {"facing": "north", "lit": lit})
            shoot_front(out, label, block, {"facing": "north", "lit": lit})
        shoot_gui(out, block, block)
    # Le châssis câblé : les bus doivent tomber au milieu de ses connecteurs.
    clear()
    floor(-2, 6, -1, 5)
    place("chassis", {"facing": "north", "lit": "true"}, 1.5, 0, 1.5)
    place("bus_cable_32", cable_state("west", "east"), 2.5, 0, 1.5)
    place("bus_cable_8", cable_state("west", "east"), 0.5, 0, 1.5)
    place("signal_cable", cable_state("up", "down"), 1.5, 1, 1.5)
    render(out / "scene_phase6_cables.png", (0.4, 2.9, -2.6), (2.0, 0.6, 2.0), lens=48, size=(1100, 620))
    for name, lit in (("scene_phase6", "false"), ("scene_phase6_lit", "true")):
        clear()
        floor(-2, 7, -1, 5)
        # De face, +x est à gauche.
        for x, block in zip((3.9, 2.6, 1.3, 0), PHASE6):
            place(block, {"facing": "north", "lit": lit}, x, 0, 1.4)
        place("pcb", {"facing": "north", "lit": lit}, 5.2, 0, 1.4)
        render(out / f"{name}.png", (2.6, 3.0, -3.6), (2.5, 0.35, 1.8), lens=40, size=(1200, 640))


def shoot_phase7(out):
    """Les deux machines et le contacteur dans leurs deux états, puis deux scènes."""
    for block in ("coil_winder", "vacuum_pump"):
        for label, lit in ((block, "false"), (f"{block}_lit", "true")):
            shoot_block(out, label, block, {"facing": "north", "lit": lit})
            shoot_front(out, label, block, {"facing": "north", "lit": lit})
        shoot_gui(out, block, block)
    for label, closed in (("contactor", "false"), ("contactor_closed", "true")):
        shoot_block(out, label, "contactor", {"facing": "north", "closed": closed})
        render(out / f"{label}__profil.png", (-3, 0.5, 0.5), (0.5, 0.5, 0.5), ortho=1.2)
    # Contacteur entre deux câbles (les bornes doivent les prolonger) et machines alimentées.
    for name, on in (("scene_phase7", "false"), ("scene_phase7_lit", "true")):
        clear()
        floor(-2, 6, -1, 6)
        place("contactor", {"facing": "west", "closed": on}, 2, 0, 1)
        for x in (1, 3):
            place("copper_cable", cable_state("west", "east"), x, 0, 1)
        for x, block in ((3, "coil_winder"), (1, "vacuum_pump")):
            place(block, {"facing": "north", "lit": on}, x, 0, 3)
            place("copper_cable", cable_state("north", "south"), x, 0, 4)
        render(out / f"{name}.png", (0.6, 3.4, -2.9), (2.3, 0.3, 2.2), lens=42, size=(1100, 680))


PHASE8_STATES = {
    "lead_battery": [(f"lead_battery_{c}" if c else "lead_battery", {"charge": str(c)}) for c in range(5)],
    "circuit_breaker": [("circuit_breaker", {"closed": "false"}), ("circuit_breaker_closed", {"closed": "true"})],
    "wire_drawer": [("wire_drawer", {"lit": "false"}), ("wire_drawer_lit", {"lit": "true"})],
}


def shoot_phase8(out):
    """Chaque état sous trois angles, le câble de puissance, puis les raccordements."""
    for block, states in PHASE8_STATES.items():
        for label, state in states:
            state = {"facing": "north", **state}
            shoot_block(out, label, block, state)
            shoot_front(out, label, block, state)
            render(out / f"{label}__profil.png", (-3, 0.5, 0.5), (0.5, 0.5, 0.5), ortho=1.2)
            render(out / f"{label}__dessus.png", (0.5, 3, 0.499), (0.5, 0.5, 0.5), ortho=1.2)
        shoot_gui(out, block, block)
    for label, connected in (("droit", ("north", "south")), ("angle", ("north", "west")),
                             ("complet", DIRECTIONS), ("isole", ())):
        shoot_block(out, f"power_cable_{label}", "power_cable", cable_state(*connected))
    shoot_gui(out, "power_cable", "power_cable")

    # Dynamo → câble de cuivre → câble de puissance → disjoncteur → batterie,
    # puis contacteur → tréfileuse. De face, +x est à gauche.
    for name, on in (("scene_phase8", False), ("scene_phase8_lit", True)):
        clear()
        floor(-2, 8, -1, 6)
        lit = "true" if on else "false"
        place("hand_crank_dynamo", {"facing": "north"}, 5, 0, 1)
        place("copper_cable", cable_state("north", "south"), 5, 0, 2)
        place("power_cable", cable_state("north", "east", "west"), 5, 0, 3)
        place("copper_cable", cable_state("west"), 6, 0, 3)
        place("circuit_breaker", {"facing": "west", "closed": lit}, 4, 0, 3)
        place("power_cable", cable_state("west", "east"), 3, 0, 3)
        place("power_cable", cable_state("west", "east", "north"), 2, 0, 3)
        place("lead_battery", {"facing": "north", "charge": "3" if on else "1"}, 2, 0, 2)
        place("contactor", {"facing": "west", "closed": lit}, 1, 0, 3)
        place("power_cable", cable_state("east", "north"), 0, 0, 3)
        place("wire_drawer", {"facing": "north", "lit": lit}, 0, 0, 2)
        place("power_cable", cable_state("up", "south"), -1, 0, 3)
        place("power_cable", cable_state("down"), -1, 1, 3)
        render(out / f"{name}.png", (2.9, 5.6, -4.4), (2.8, 0.3, 2.2), lens=36, size=(1200, 700))
        render(out / f"{name}_dos.png", (4.6, 4.2, 8.4), (2.5, 0.2, 2.4), lens=36, size=(1200, 700))


def arm_quads(turn, shoulder, elbow, wrist_down=True):
    """Bras assemblé comme le fera le code : angles en degrés autour de X (+ = vers
    l'arrière), coude relatif à l'épaule, outil gardé vertical."""
    pivot = (0.5, 0.0, 0.5)

    def part(name, transform):
        quads = mcmodel.model_quads(mcmodel.load_model(f"siliciumcraft:block/robotic_arm_{name}"))
        for quad in quads:
            quad.pos = [mcmodel.rotate(transform(p), "y", turn) for p in quad.pos]
        return quads

    def around_x(p, angle, origin):
        return mcmodel.rotate(p, "x", angle, origin=origin)

    def shift(p, o):
        return tuple(a + b for a, b in zip(p, o))

    length = 26 / 16
    s = (0.5, 14 / 16, 0.5)
    e = around_x(shift(s, (0, length, 0)), shoulder, s)
    w = around_x(shift(e, (0, length, 0)), shoulder + elbow, e)
    quads = mcmodel.state_quads("robotic_arm", {"facing": "north", "lit": "true"})
    quads += part("turret", lambda p: p)
    quads += part("lower", lambda p: around_x(shift(p, (0, s[1], 0)), shoulder, s))
    quads += part("upper", lambda p: around_x(shift(p, (e[0] - pivot[0], e[1], e[2] - pivot[2])), shoulder + elbow, e))
    quads += part("tool", lambda p: shift(p, (w[0] - 0.5, w[1] - 1.0, w[2] - 0.5)))
    return quads


def conveyor_state(left="false", right="false", running="false", facing="north"):
    return {"facing": facing, "left": left, "right": right, "running": running}


def shoot_phase9(out):
    """Chaque bloc et ses états, les pièces du bras, le bras assemblé et une ligne."""
    states = {
        "conveyor": [("conveyor", conveyor_state()), ("conveyor_left", conveyor_state(left="true")),
                     ("conveyor_right", conveyor_state(right="true"))],
        "conveyor_sorter": [("conveyor_sorter", {"facing": "north", "running": "false"})],
        **{b: [(b, {"facing": "north", "lit": "false"}), (f"{b}_lit", {"facing": "north", "lit": "true"})]
           for b in ("conveyor_motor", "optical_sensor", "robotic_arm")},
    }
    for block, variants in states.items():
        for label, state in variants:
            shoot_block(out, label, block, state)
            shoot_front(out, label, block, state)
            render(out / f"{label}__profil.png", (-3, 0.5, 0.5), (0.5, 0.5, 0.5), ortho=1.2)
            render(out / f"{label}__dessus.png", (0.5, 3, 0.499), (0.5, 0.5, 0.5), ortho=1.2)
        shoot_gui(out, block, block)
    shoot_gui(out, "robotic_arm", "robotic_arm")
    clear()
    add_quads("dessous", mcmodel.state_quads("conveyor_sorter", {"facing": "north", "running": "false"}))
    render(out / "conveyor_sorter__dessous.png", (-0.9, -0.9, -1.6), (0.5, 0.45, 0.5), lens=62)
    for name in ("turret", "lower", "upper", "tool"):
        clear()
        add_quads(name, mcmodel.model_quads(mcmodel.load_model(f"siliciumcraft:block/robotic_arm_{name}")))
        center = (0.5, {"turret": 0.8, "tool": 0.8}.get(name, 0.8), 0.5)
        render(out / f"robotic_arm_{name}__vue.png", (-2.6, 2.2, -3.0), center, ortho=2.4)
        render(out / f"robotic_arm_{name}__profil.png", (-4, center[1], 0.5), center, ortho=2.4)

    for name, angles in (("plie", (0, 30, -115)), ("tendu", (0, -35, -55)), ("droit", (0, 0, 0))):
        clear()
        floor(-2, 3, -2, 3)
        add_quads("bras", arm_quads(*angles))
        render(out / f"arm_{name}__profil.png", (-8, 1.7, 0.2), (0.5, 1.7, 0.2), ortho=4.6, size=(600, 600))
        render(out / f"arm_{name}__vue.png", (-3.6, 3.6, -4.2), (0.5, 1.4, 0.3), lens=50, size=(600, 600))

    for suffix, running, lit in (("", "false", "false"), ("_lit", "true", "true")):
        clear()
        floor(-3, 7, -2, 6)
        # Ligne vers le nord, une entrée latérale, puis un aiguillage.
        for z in (4, 3, 1):
            place("conveyor", conveyor_state(running=running), 2, 0, z)
        place("conveyor", conveyor_state(left="true", running=running), 2, 0, 2)
        place("conveyor", conveyor_state(running=running, facing="east"), 1, 0, 2)
        place("conveyor_sorter", {"facing": "north", "running": running}, 2, 0, 0)
        place("conveyor", conveyor_state(running=running, facing="east"), 3, 0, 0)
        place("conveyor", conveyor_state(running=running, facing="west"), 1, 0, 0)
        place("conveyor", conveyor_state(running=running), 2, 0, -1)
        place("conveyor_motor", {"facing": "west", "lit": lit}, 3, 0, 4)
        place("optical_sensor", {"facing": "west", "lit": lit}, 3, 0, 1)
        place("bus_cable_8", cable_state("down", "up"), 3, 1, 4)
        add_quads("bras", [mcmodel.Quad([(p[0] + 4, p[1], p[2] + 2) for p in q.pos], q.uv, q.texture,
                                        q.render_type, q.shade) for q in arm_quads(90, 20, -105)])
        place("power_cable", cable_state("north", "south"), 4, 0, 3)
        render(out / f"scene_phase9{suffix}.png", (-2.2, 4.8, -4.6), (2.4, 0.5, 1.7), lens=40, size=(1200, 760))


LINE = (("screen_printer", 1), ("pick_and_place", 2), ("reflow_oven", 3), ("depaneler", 1))


def part_state(part, count, lit, facing="north"):
    state = {"facing": facing, "lit": lit}
    if count > 1:
        state["part"] = str(part)
    return state


def place_machine(block, count, lit, x, z=0):
    """Machine posée avec sa case d'entrée en x ; les suivantes vont vers l'ouest."""
    for part in range(count):
        place(block, part_state(part, count, lit), x - part, 0, z)


def place_part(name, offset):
    """Pièce mobile : `offset` en pixels depuis son repère (base à y = 0)."""
    quads = mcmodel.model_quads(mcmodel.load_model(f"siliciumcraft:block/{name}"))
    add_quads(name, quads, lambda p: tuple(c + o / 16 for c, o in zip(p, offset)))


def panel_quads(x0, x1):
    """Panneau témoin posé à y = 12, comme le dessinera le code."""
    quads, colors = [], []
    lo, hi = (x0, 12 / 16, 3.5 / 16), (x1, 12.5 / 16, 12.5 / 16)
    for direction in DIRECTIONS:
        pos = [tuple((lo, hi)[v[i]][i] for i in range(3)) for v in mcmodel.FACE_VERTICES[direction]]
        quads.append(mcmodel.Quad(pos, [(0, 0)] * 4, None, "minecraft:solid"))
        colors.append((0.85, 0.45, 0.2))
    add_quads("panneau", quads, colors=colors)


def shoot_phase10(out):
    """Chaque machine éteinte et allumée, les machines longues assemblées, les pièces, la ligne."""
    for block, count in (*LINE, ("supervision_station", 1), ("reel_winder", 1)):
        for suffix, lit in (("", "false"), ("_lit", "true")):
            clear()
            place_machine(block, count, lit, 0)
            cx = 0.5 - (count - 1) / 2
            target, far = (cx, 0.45, 0.5), 1.3 + (count - 1) * 0.5
            for view, at in (("avant", (-1.25 * far, 1.25 * far, -2.25 * far)),
                             ("arriere", (1.25 * far, 1.25 * far, 2.25 * far))):
                render(out / f"{block}{suffix}__{view}.png", (cx + at[0], 0.5 + at[1], 0.5 + at[2]), target,
                       lens=62, size=(600, 450))
            render(out / f"{block}{suffix}__face.png", (cx, 0.5, -6), (cx, 0.5, 0.5), ortho=max(count, 1.35) + 0.15,
                   size=(600, 450))
            render(out / f"{block}{suffix}__dessus.png", (cx, 6, 0.499), (cx, 0.5, 0.5), ortho=max(count, 1.35) + 0.15,
                   size=(600, 450))
            # Bouts : entrée (est, +x) et sortie (ouest).
            render(out / f"{block}{suffix}__entree.png", (6, 0.5, 0.5), (0.5, 0.5, 0.5), ortho=1.6, size=(600, 450))
        clear()
        place_machine(block, count, "false", 0)
        render(out / f"{block}__dessous.png", (cx - 1.25, -1.3, -2.0), (cx, 0.5, 0.5), lens=62, size=(600, 450))
        shoot_gui(out, block, block)
    shoot_block(out, "network_cable_droit", "network_cable", cable_state("north", "south"))
    shoot_block(out, "network_cable_complet", "network_cable", cable_state(*DIRECTIONS))
    shoot_gui(out, "network_cable", "network_cable")
    for name in ("screen_printer_squeegee", "pick_and_place_head", "depaneler_saw"):
        clear()
        place_part(name, (0, 0, 0))
        render(out / f"{name}__vue.png", (-0.6, 0.8, -0.9), (0.5, 0.1, 0.55), lens=62, size=(600, 450))

    for suffix, lit in (("", "false"), ("_lit", "true")):
        clear()
        floor(-9, 3, -2, 4)
        # D'est (+x, à gauche de l'image) en ouest : convoyeur, les quatre machines, convoyeur.
        x = 0
        place("conveyor", conveyor_state(running=lit, facing="west"), 1, 0, 0)
        for block, count in LINE:
            place_machine(block, count, lit, x)
            x -= count
        place("conveyor", conveyor_state(running=lit, facing="west"), x, 0, 0)
        place_part("screen_printer_squeegee", (0, 13.25, 1))
        place_part("pick_and_place_head", (-12, 12.5, 0))
        place_part("depaneler_saw", (-6 * 16, 11, 0))
        panel_quads(0.6, 1.9)
        panel_quads(-1.1, 0.2)
        place("network_cable", cable_state("up", "east", "west"), 0, -0.001, 1)
        place("supervision_station", {"facing": "north", "lit": lit}, -1, 0, 2)
        place("reel_winder", {"facing": "north", "lit": lit}, 0, 0, 2)
        for i, cable in enumerate((("east", "west"),) * 3):
            place("network_cable", cable_state(*cable), -2 - i, 0, 2)
        render(out / f"scene_phase10{suffix}.png", (-0.2, 5.6, -7.2), (-2.8, 0.1, 0.9), lens=40, size=(1500, 760))
        render(out / f"scene_phase10_face{suffix}.png", (-3.0, 1.8, -15), (-3.0, 0.5, 0.5), lens=62, size=(1500, 420))


def shoot_phase11(out):
    """Inséreuse et machine à vague, leur tête, et la ligne complète bout à bout."""
    for block, count in (("inserter", 2), ("wave_solderer", 3)):
        cx = 0.5 - (count - 1) / 2
        target, far = (cx, 0.45, 0.5), 1.3 + (count - 1) * 0.5
        for suffix, lit in (("", "false"), ("_lit", "true")):
            clear()
            place_machine(block, count, lit, 0)
            for view, at in (("avant", (-1.25 * far, 1.25 * far, -2.25 * far)),
                             ("arriere", (1.25 * far, 1.25 * far, 2.25 * far))):
                render(out / f"{block}{suffix}__{view}.png", (cx + at[0], 0.5 + at[1], 0.5 + at[2]), target,
                       lens=62, size=(600, 450))
            render(out / f"{block}{suffix}__face.png", (cx, 0.5, -6), (cx, 0.5, 0.5), ortho=count + 0.15,
                   size=(600, 450))
            render(out / f"{block}{suffix}__dessus.png", (cx, 6, 0.499), (cx, 0.5, 0.5), ortho=count + 0.15,
                   size=(600, 450))
            render(out / f"{block}{suffix}__entree.png", (6, 0.5, 0.5), (0.5, 0.5, 0.5), ortho=1.6, size=(600, 450))
        clear()
        place_machine(block, count, "false", 0)
        render(out / f"{block}__dessous.png", (cx - 1.25, -1.3, -2.0), (cx, 0.5, 0.5), lens=62, size=(600, 450))
        shoot_gui(out, block, block)
    clear()
    place_part("inserter_head", (0, 0, 0))
    render(out / "inserter_head__vue.png", (-0.1, 0.55, -0.35), (0.5, 0.12, 0.55), lens=62, size=(600, 450))
    render(out / "inserter_head__face.png", (0.5, 0.125, -4), (0.5, 0.125, 0.5), ortho=0.6, size=(600, 450))
    # La tête aux deux bouts et au milieu de sa course, haute puis descendue de 1,5 px.
    for name, y in (("course", 12.5), ("course_basse", 11)):
        clear()
        place_machine("inserter", 2, "true", 0)
        for x in (-20, -8, 4):
            place_part("inserter_head", (x, y, 0))
        panel_quads(-0.9, -0.3)
        panel_quads(0.1, 0.7)
        render(out / f"inserter_head__{name}.png", (0, 0.8, -6), (0, 0.8, 0.5), ortho=2.15, size=(600, 450))

    for suffix, lit in (("", "false"), ("_lit", "true")):
        clear()
        floor(-12, 3, -2, 3)
        place("conveyor", conveyor_state(running=lit, facing="west"), 1, 0, 0)
        x = 0
        for block, count in (("pick_and_place", 2), ("reflow_oven", 3), ("inserter", 2), ("wave_solderer", 3),
                             ("depaneler", 1)):
            place_machine(block, count, lit, x)
            x -= count
        place("conveyor", conveyor_state(running=lit, facing="west"), x, 0, 0)
        place_part("pick_and_place_head", (4, 12.5, 0))
        place_part("inserter_head", (-5 * 16 - 8, 12.5, 0))
        panel_quads(-5.9, -5.3)
        panel_quads(-8.3, -7.7)
        render(out / f"scene_phase11{suffix}.png", (-0.8, 5.0, -7.5), (-5.6, 0.2, 0.7), lens=40, size=(1500, 700))
        render(out / f"scene_phase11_face{suffix}.png", (-4.5, 1.6, -22), (-4.5, 0.5, 0.5), lens=62,
               size=(1800, 360))


def shoot_phase12(out):
    """Ligne de gravure et perceuse multibroche, son portique, puis la ligne avec le sérigraphe."""
    for block, count in (("etching_line", 3), ("spindle_drill", 2)):
        cx = 0.5 - (count - 1) / 2
        target, far = (cx, 0.45, 0.5), 1.3 + (count - 1) * 0.5
        for suffix, lit in (("", "false"), ("_lit", "true")):
            clear()
            place_machine(block, count, lit, 0)
            for view, at in (("avant", (-1.25 * far, 1.25 * far, -2.25 * far)),
                             ("arriere", (1.25 * far, 1.25 * far, 2.25 * far))):
                render(out / f"{block}{suffix}__{view}.png", (cx + at[0], 0.5 + at[1], 0.5 + at[2]), target,
                       lens=62, size=(600, 450))
            render(out / f"{block}{suffix}__face.png", (cx, 0.5, -6), (cx, 0.5, 0.5), ortho=count + 0.15,
                   size=(600, 450))
            render(out / f"{block}{suffix}__dessus.png", (cx, 6, 0.499), (cx, 0.5, 0.5), ortho=count + 0.15,
                   size=(600, 450))
            render(out / f"{block}{suffix}__entree.png", (6, 0.5, 0.5), (0.5, 0.5, 0.5), ortho=1.6, size=(600, 450))
        clear()
        place_machine(block, count, "false", 0)
        render(out / f"{block}__dessous.png", (cx - 1.25, -1.3, -2.0), (cx, 0.5, 0.5), lens=62, size=(600, 450))
        shoot_gui(out, block, block)
    clear()
    place_part("spindle_drill_gantry", (0, 0, 0))
    render(out / "spindle_drill_gantry__vue.png", (-0.1, 0.55, -0.35), (0.5, 0.1, 0.55), lens=62, size=(600, 450))
    render(out / "spindle_drill_gantry__face.png", (0.5, 0.11, -4), (0.5, 0.11, 0.5), ortho=0.5, size=(600, 450))
    # Le portique aux bouts et au milieu de sa course, haut puis descendu de 1 px.
    for name, y in (("course", 12.5), ("course_basse", 11.5)):
        clear()
        place_machine("spindle_drill", 2, "true", 0)
        for x, z in ((-20, -1.5), (-8, 0), (4, 1.5)):
            place_part("spindle_drill_gantry", (x, y, z))
        panel_quads(-0.9, -0.3)
        panel_quads(0.1, 0.7)
        render(out / f"spindle_drill_gantry__{name}.png", (0, 0.8, -6), (0, 0.8, 0.5), ortho=2.15, size=(600, 450))

    for suffix, lit in (("", "false"), ("_lit", "true")):
        clear()
        floor(-8, 3, -2, 3)
        place("conveyor", conveyor_state(running=lit, facing="west"), 1, 0, 0)
        x = 0
        for block, count in (("etching_line", 3), ("spindle_drill", 2), ("screen_printer", 1)):
            place_machine(block, count, lit, x)
            x -= count
        place("conveyor", conveyor_state(running=lit, facing="west"), x, 0, 0)
        place_part("spindle_drill_gantry", (-3 * 16 - 8, 12.5, 0))
        place_part("screen_printer_squeegee", (-5 * 16, 13.25, 1))
        panel_quads(-2.9, -2.3)
        panel_quads(-4.3, -3.7)
        render(out / f"scene_phase12{suffix}.png", (0.4, 4.8, -6.6), (-2.2, 0.2, 0.6), lens=40, size=(1500, 720))
        render(out / f"scene_phase12_face{suffix}.png", (-2.5, 1.6, -14), (-2.5, 0.5, 0.5), lens=62,
               size=(1500, 380))


def shoot_phase13(out):
    """Ligne de passifs et ligne de transistors, puis les deux avant le four à refusion."""
    for block in ("passives_line", "discretes_line"):
        count, cx, target, far = 3, -0.5, (-0.5, 0.45, 0.5), 2.3
        for suffix, lit in (("", "false"), ("_lit", "true")):
            clear()
            place_machine(block, count, lit, 0)
            for view, at in (("avant", (-1.25 * far, 1.25 * far, -2.25 * far)),
                             ("arriere", (1.25 * far, 1.25 * far, 2.25 * far))):
                render(out / f"{block}{suffix}__{view}.png", (cx + at[0], 0.5 + at[1], 0.5 + at[2]), target,
                       lens=62, size=(600, 450))
            render(out / f"{block}{suffix}__face.png", (cx, 0.5, -6), (cx, 0.5, 0.5), ortho=count + 0.15,
                   size=(600, 450))
            render(out / f"{block}{suffix}__dessus.png", (cx, 6, 0.499), (cx, 0.5, 0.5), ortho=count + 0.15,
                   size=(600, 450))
            render(out / f"{block}{suffix}__entree.png", (6, 0.5, 0.5), (0.5, 0.5, 0.5), ortho=1.6, size=(600, 450))
        clear()
        place_machine(block, count, "false", 0)
        render(out / f"{block}__dessous.png", (cx - 1.25, -1.3, -2.0), (cx, 0.5, 0.5), lens=62, size=(600, 450))
        shoot_gui(out, block, block)

    for suffix, lit in (("", "false"), ("_lit", "true")):
        clear()
        floor(-11, 3, -2, 3)
        place("conveyor", conveyor_state(running=lit, facing="west"), 1, 0, 0)
        x = 0
        for block in ("passives_line", "discretes_line", "reflow_oven"):
            place_machine(block, 3, lit, x)
            x -= 3
        place("conveyor", conveyor_state(running=lit, facing="west"), x, 0, 0)
        # Petits items témoins sur les courroies.
        for k in (-0.8, -2.0, -3.9, -5.1):
            panel_quads(k, k + 0.3)
        render(out / f"scene_phase13{suffix}.png", (0.3, 6.0, -9.2), (-3.6, 0.0, 0.7), lens=40, size=(1500, 700))
        render(out / f"scene_phase13_face{suffix}.png", (-4, 1.6, -19), (-4, 0.5, 0.5), lens=62, size=(1800, 380))


PHASE14 = (("pod_loader", 2), ("photo_cell", 3), ("process_cell", 3), ("wafer_prober", 2))


def rail_state(*connected):
    return {d: "true" if d in connected else "false" for d in DIRECTIONS[:4]}


def hanging_pod(x, y, z, drop, name="wafer_pod_closed"):
    """Chariot au bloc de rail (x, y, z), pince descendue de `drop` px et sa boîte, comme le fera le code."""
    base = (x * 16, y * 16, z * 16)
    place_part("hoist_vehicle", base)
    grip = 6 - drop - 3                                     # base de la pince, attaches sous le chariot
    place_part("hoist_gripper", (base[0], base[1] + grip, base[2]))
    belt = mcmodel.model_quads(mcmodel.load_model("siliciumcraft:block/hoist_belt"))
    for dx, dz in ((-3, -3), (3, -3), (-3, 3), (3, 3)):
        quads = [mcmodel.Quad([(x + p[0] + dx / 16, y + (grip + 3 + p[1] * drop) / 16, z + p[2] + dz / 16)
                               for p in q.pos], q.uv, q.texture, q.render_type, q.shade) for q in belt]
        add_quads("sangle", quads)
    place_part(name, (base[0], base[1] + grip - 7.75, base[2]))


def shoot_phase14(out):
    """Les quatre machines, le rail et ses raccords, le dock, les pièces mobiles et la scène."""
    for block, count in PHASE14:
        cx = 0.5 - (count - 1) / 2
        target, far = (cx, 0.45, 0.5), 1.3 + (count - 1) * 0.5
        for suffix, lit in (("", "false"), ("_lit", "true")):
            clear()
            place_machine(block, count, lit, 0)
            for view, at in (("avant", (-1.25 * far, 1.25 * far, -2.25 * far)),
                             ("arriere", (1.25 * far, 1.25 * far, 2.25 * far))):
                render(out / f"{block}{suffix}__{view}.png", (cx + at[0], 0.5 + at[1], 0.5 + at[2]), target,
                       lens=62, size=(600, 450))
            width = max(count, 1.35) + 0.15
            render(out / f"{block}{suffix}__face.png", (cx, 0.5, -6), (cx, 0.5, 0.5), ortho=width, size=(600, 450))
            render(out / f"{block}{suffix}__dessus.png", (cx, 6, 0.499), (cx, 0.5, 0.5), ortho=width, size=(600, 450))
            render(out / f"{block}{suffix}__entree.png", (6, 0.5, 0.5), (0.5, 0.5, 0.5), ortho=1.6, size=(600, 450))
        clear()
        place_machine(block, count, "false", 0)
        render(out / f"{block}__dessous.png", (cx - 1.25, -1.3, -2.0), (cx, 0.5, 0.5), lens=62, size=(600, 450))
        shoot_gui(out, block, block)

    for label, connected in (("droit", ("north", "south")), ("virage", ("north", "east")),
                             ("te", ("north", "east", "south")), ("croix", DIRECTIONS[:4]),
                             ("bout", ("south",)), ("isole", ())):
        clear()
        place("ceiling_rail", rail_state(*connected), 0, 0, 0)
        for side, (x, z) in (("north", (0, -1)), ("south", (0, 1)), ("east", (1, 0)), ("west", (-1, 0))):
            if side in connected:
                back = {"north": "south", "south": "north", "east": "west", "west": "east"}[side]
                place("ceiling_rail", rail_state(back, side), x, 0, z)
        render(out / f"ceiling_rail_{label}__vue.png", (-2.6, 3.8, -3.6), (0.5, 0.8, 0.5), lens=45, size=(600, 450))
        render(out / f"ceiling_rail_{label}__dessous.png", (-2.2, -2.0, -3.0), (0.5, 0.85, 0.5), lens=45,
               size=(600, 450))
    shoot_gui(out, "ceiling_rail", "ceiling_rail")

    for suffix, lit in (("", "false"), ("_lit", "true")):
        state = {"facing": "north", "lit": lit}
        clear()
        place("hoist_dock", state, 0, 0, 0)
        for view, at in (("avant", (-0.9, 1.5, -1.9)), ("arriere", (1.9, 1.7, 2.6)), ("dessous", (-0.9, -0.7, -1.7))):
            render(out / f"hoist_dock{suffix}__{view}.png", at, (0.5, 0.55, 0.5), lens=62, size=(600, 450))
        render(out / f"hoist_dock{suffix}__face.png", (0.5, 0.5, -4), (0.5, 0.5, 0.5), ortho=1.6, size=(600, 450))
    clear()
    place("hoist_dock", {"facing": "north", "lit": "true"}, 0, 0, 0)
    place("ceiling_rail", rail_state("north", "south"), 0, 0, -1)
    place_part("hoist_vehicle", (0, 0, 0))
    render(out / "hoist_dock__gare.png", (-1.4, -0.1, -2.0), (0.5, 0.6, 0.2), lens=55, size=(600, 450))
    shoot_gui(out, "hoist_dock", "hoist_dock")

    for name, y in (("hoist_vehicle", 0.55), ("hoist_gripper", 0.1), ("wafer_pod_closed", 0.28),
                    ("wafer_pod_empty", 0.28)):
        clear()
        place_part(name, (0, 0, 0))
        render(out / f"{name}__vue.png", (-0.6, y + 0.7, -1.0), (0.5, y, 0.5), lens=62, size=(600, 450))
    shoot_gui(out, "wafer_pod", "wafer_pod")
    shoot_gui(out, "wafer_pod_closed", "wafer_pod_closed")
    clear()
    place("ceiling_rail", rail_state("east", "west"), 0, 0, 0)
    hanging_pod(0, 0, 0, 10)
    render(out / "hoist_attelage__face.png", (0.5, 0.2, -5), (0.5, 0.2, 0.5), ortho=1.9, size=(600, 450))
    render(out / "hoist_attelage__vue.png", (-1.2, 0.7, -1.9), (0.5, 0.25, 0.5), lens=55, size=(600, 450))

    for suffix, lit in (("", "false"), ("_lit", "true")):
        clear()
        floor(-3, 12, -2, 4)
        # De face, +x est à gauche : chargeur, photolithographie, procédés, testeur.
        x = 9
        for block, count in PHASE14:
            place_machine(block, count, lit, x)
            x -= count
        # Rail deux blocs au-dessus, virage vers le sud puis dock.
        for i in range(0, 10):
            place("ceiling_rail", rail_state("west") if i == 9 else rail_state("east", "west"), i, 2, 0)
        place("ceiling_rail", rail_state("east", "south"), -1, 2, 0)
        place("ceiling_rail", rail_state("north", "south"), -1, 2, 1)
        place("hoist_dock", {"facing": "north", "lit": lit}, -1, 2, 2)
        hanging_pod(3, 2, 0, 11)
        for bx, name in ((8, "wafer_pod_closed"), (5, "wafer_pod_empty"), (0, "wafer_pod_closed")):
            place_part(name, (bx * 16, 16, 0))
        render(out / f"scene_phase14{suffix}.png", (-3.4, 5.0, -10.4), (3.6, 1.15, 0.9), lens=40, size=(1500, 860))
        render(out / f"scene_phase14_face{suffix}.png", (4.5, 2.2, -19), (4.5, 1.45, 0.5), lens=62, size=(1600, 520))


def shoot_challenges(out):
    shoot_block(out, "challenge_bench", "challenge_bench", {"facing": "north"})
    shoot_front(out, "challenge_bench", "challenge_bench")
    shoot_gui(out, "challenge_bench", "challenge_bench")


def main():
    out = Path(sys.argv[sys.argv.index("--") + 1])
    out.mkdir(parents=True, exist_ok=True)
    setup()
    if "phase6" in sys.argv:                  # seulement la phase 6, pour itérer
        shoot_phase6(out)
        return
    if "phase7" in sys.argv:                  # seulement la phase 7, pour itérer
        shoot_phase7(out)
        return
    if "phase9" in sys.argv:                  # seulement la phase 9, pour itérer
        shoot_phase9(out)
        return
    if "phase10" in sys.argv:                 # seulement la phase 10, pour itérer
        shoot_phase10(out)
        return
    if "phase11" in sys.argv:                 # seulement la phase 11, pour itérer
        shoot_phase11(out)
        return
    if "phase12" in sys.argv:                 # seulement la phase 12, pour itérer
        shoot_phase12(out)
        return
    if "phase13" in sys.argv:                 # seulement la phase 13, pour itérer
        shoot_phase13(out)
        return
    if "phase14" in sys.argv:                 # seulement la phase 14, pour itérer
        shoot_phase14(out)
        return
    if "challenges" in sys.argv:              # seulement le banc de défis, pour itérer
        shoot_challenges(out)
        return
    if "phase8" in sys.argv:                  # seulement la phase 8, pour itérer
        shoot_phase8(out)
        return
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
    shoot_phase5(out)
    shoot_phase6(out)
    shoot_phase7(out)
    shoot_phase8(out)
    shoot_phase9(out)
    shoot_phase10(out)
    shoot_phase11(out)
    shoot_phase12(out)
    shoot_phase13(out)
    shoot_phase14(out)
    shoot_challenges(out)


if __name__ == "__main__":
    main()
