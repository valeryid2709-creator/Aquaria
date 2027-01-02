import bpy
import json
import math
import mathutils
import pathlib
import urllib.request
import urllib.parse

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT = ROOT / "app" / "src" / "main" / "assets" / "house_scene.glb"
CACHE = ROOT / ".asset-cache"
CREDITS = ROOT / "assets" / "CREDITS.md"
API = "https://api.polyhaven.com"
UA = "SuburbanHouse/0.1 (https://github.com/valeryid2709-creator/Aquaria; 3D scene builder)"

def get_json(url):
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=90) as r:
        return json.loads(r.read().decode("utf-8"))

def download(url, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=180) as r, open(path, "wb") as f:
        f.write(r.read())
    return path

def material(name, color, roughness=0.8, metallic=0.0):
    m = bpy.data.materials.new(name)
    m.diffuse_color = (*color, 1.0)
    m.use_nodes = True
    p = m.node_tree.nodes.get("Principled BSDF")
    p.inputs["Base Color"].default_value = (*color, 1.0)
    p.inputs["Roughness"].default_value = roughness
    p.inputs["Metallic"].default_value = metallic
    return m

def cube(name, loc, size, mat):
    bpy.ops.mesh.primitive_cube_add(size=1, location=loc)
    o = bpy.context.object
    o.name = name
    o.dimensions = size
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    o.data.materials.append(mat)
    return o

def find_asset(assets, wanted):
    target = wanted.casefold()
    exact = [(k, v) for k, v in assets.items() if v.get("name", "").casefold() == target]
    if exact:
        return exact[0]
    return next(((k, v) for k, v in assets.items() if target in v.get("name", "").casefold()), (None, None))

def import_asset(asset_id, target_pos, target_width):
    data = get_json(f"{API}/files/{urllib.parse.quote(asset_id)}")
    variants = data.get("gltf") or {}
    variant = variants.get("2k") or variants.get("1k") or variants.get("4k")
    if not variant:
        print("No glTF variant:", asset_id)
        return False
    main = variant.get("gltf") or variant.get("glb") or variant.get("file")
    if not isinstance(main, dict) or not main.get("url"):
        print("No main glTF file:", asset_id)
        return False
    folder = CACHE / asset_id
    name = pathlib.Path(urllib.parse.urlparse(main["url"]).path).name or (asset_id + ".gltf")
    main_path = download(main["url"], folder / name)
    for rel, item in (variant.get("include") or {}).items():
        if isinstance(item, dict) and item.get("url"):
            download(item["url"], folder.joinpath(*pathlib.PurePosixPath(rel).parts))
    before = set(bpy.context.scene.objects)
    try:
        bpy.ops.import_scene.gltf(filepath=str(main_path))
    except Exception as exc:
        print("Could not import", asset_id, exc)
        return False
    imported = [o for o in bpy.context.scene.objects if o not in before]
    points = []
    for obj in imported:
        if obj.type == "MESH":
            points.extend([obj.matrix_world @ mathutils.Vector(c) for c in obj.bound_box])
    if not points:
        return False
    low = [min(p[i] for p in points) for i in range(3)]
    high = [max(p[i] for p in points) for i in range(3)]
    extent = max(high[i] - low[i] for i in range(3))
    factor = target_width / max(extent, 0.001)
    center = [(low[i] + high[i]) * 0.5 for i in range(3)]
    root = bpy.data.objects.new("AssetRoot_" + asset_id, None)
    bpy.context.collection.objects.link(root)
    for obj in imported:
        world = obj.matrix_world.copy()
        obj.parent = root
        obj.matrix_world = world
    root.scale = (factor, factor, factor)
    root.location = (target_pos[0] - center[0] * factor,
                     target_pos[1] - center[1] * factor,
                     target_pos[2] - low[2] * factor)
    return True

def build_house():
    wall = material("Warm plaster", (0.78, 0.75, 0.68))
    floor = material("Oak floor", (0.36, 0.23, 0.13), 0.65)
    ceiling = material("Ceiling paint", (0.88, 0.87, 0.82))
    glass = material("Window glass", (0.18, 0.35, 0.46), 0.18)
    trim = material("Window trim", (0.91, 0.90, 0.84))
    cabinet = material("Kitchen cabinetry", (0.30, 0.26, 0.21))
    stone = material("Countertop", (0.63, 0.61, 0.56), 0.3)
    grass = material("Lawn", (0.12, 0.23, 0.10))
    road = material("Road", (0.075, 0.08, 0.085))
    siding = material("Neighbor siding", (0.62, 0.58, 0.50))

    cube("House floor", (0, 0, 0), (12, 9, 0.18), floor)
    cube("Ceiling", (0, 0, 3.05), (12, 9, 0.16), ceiling)
    h, t = 3.0, 0.16
    cube("West wall", (-5.92, 0, h/2), (t, 9, h), wall)
    cube("East wall", (5.92, 0, h/2), (t, 9, h), wall)
    for y, label in [(-4.42, "Front"), (4.42, "Rear")]:
        for x, width in [(-4.65, 2.7), (0, 2.3), (4.65, 2.7)]:
            cube(label + " wall", (x, y, h/2), (width, t, h), wall)
        for x in (-2.75, 2.75):
            cube(label + " window", (x, y, 1.85), (2.1, 0.035, 1.45), glass)
            cube(label + " sill", (x, y, 1.08), (2.2, 0.12, 0.10), trim)
            cube(label + " header", (x, y, 2.60), (2.2, 0.12, 0.10), trim)

    # Central corridor; openings at its ends connect the rooms.
    cube("West corridor partition north", (-1.05, 2.0, h/2), (t, 5.0, h), wall)
    cube("West corridor partition south", (-1.05, -2.55, h/2), (t, 2.8, h), wall)
    cube("East corridor partition north", (1.05, 2.0, h/2), (t, 5.0, h), wall)
    cube("East corridor partition south", (1.05, -2.55, h/2), (t, 2.8, h), wall)
    cube("Bedroom-office partition left", (3.45, 0.42, h/2), (4.8, t, h), wall)
    cube("Bedroom-office partition right", (5.55, 0.42, h/2), (0.7, t, h), wall)

    cube("Kitchen base units", (-4.75, 1.45, 0.48), (1.7, 3.8, 0.95), cabinet)
    cube("Kitchen worktop", (-4.75, 1.45, 1.02), (1.82, 3.9, 0.12), stone)
    cube("Kitchen upper units", (-4.75, 2.25, 2.15), (1.6, 2.0, 0.8), cabinet)
    cube("Kitchen island", (-2.6, -0.8, 0.48), (1.15, 2.0, 0.95), cabinet)
    cube("Island stone top", (-2.6, -0.8, 1.02), (1.25, 2.1, 0.12), stone)

    cube("Front lawn", (0, -8.0, -0.18), (34, 8, 0.25), grass)
    cube("Suburban road", (0, -13.0, -0.12), (34, 4.2, 0.18), road)
    cube("Sidewalk", (0, -10.8, -0.04), (34, 0.8, 0.12), trim)
    for x in (-12, 12):
        cube("Neighbor house", (x, -10.0, 1.4), (6.0, 4.0, 2.8), siding)
        cube("Neighbor roof", (x, -10.0, 3.0), (6.5, 4.5, 0.25), ceiling)

def main():
    bpy.ops.object.select_all(action="SELECT")
    bpy.ops.object.delete(use_global=False)
    for m in list(bpy.data.materials):
        bpy.data.materials.remove(m)
    build_house()

    models = get_json(API + "/assets?type=models")
    wanted = [
        ("Sofa 02", (-3.1, 1.0, 0.1), 2.0),
        ("Dining Table", (-3.1, -2.5, 0.1), 1.6),
        ("Metal Office Desk", (3.6, 2.5, 0.1), 1.6),
        ("Old Bed Frame", (3.5, -2.4, 0.1), 2.0),
        ("Tree Small 02", (-9.0, -8.0, 0.0), 4.0),
        ("Jacaranda Tree", (9.0, -8.5, 0.0), 4.5),
    ]
    used = []
    for title, pos, width in wanted:
        asset_id, meta = find_asset(models, title)
        if asset_id and import_asset(asset_id, pos, width):
            used.append((asset_id, meta.get("name", title)))

    # Temporary parked-car geometry; replace with a licensed vehicle asset when one is selected.
    car = material("Car paint", (0.22, 0.28, 0.34), 0.28, 0.35)
    tire = material("Tire rubber", (0.025, 0.025, 0.025))
    cube("Parked car body", (0, -12.0, 0.48), (3.7, 1.7, 0.8), car)
    for x in (-1.15, 1.15):
        for y in (-12.7, -11.3):
            bpy.ops.mesh.primitive_cylinder_add(vertices=24, radius=0.32, depth=0.18,
                                                location=(x, y, 0.28), rotation=(math.pi/2, 0, 0))
            bpy.context.object.data.materials.append(tire)

    OUT.parent.mkdir(parents=True, exist_ok=True)
    bpy.ops.object.select_all(action="SELECT")
    bpy.ops.export_scene.gltf(filepath=str(OUT), export_format="GLB",
                              export_apply=True, export_materials="EXPORT")
    lines = ["# Asset credits", "", "External models included in this scene (Poly Haven, CC0):"]
    lines += [f"- {name} ({asset_id}) — https://polyhaven.com/a/{asset_id}" for asset_id, name in used]
    lines += ["", "Poly Haven assets are CC0. API use follows its terms and the project-specific User-Agent."]
    CREDITS.write_text("\\n".join(lines) + "\\n", encoding="utf-8")
    print("Exported", OUT, "with", len(used), "external Poly Haven models")

if __name__ == "__main__":
    main()
