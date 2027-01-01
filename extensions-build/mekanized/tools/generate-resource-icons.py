"""Bake recipe icons from a Mekanized distribution JAR. Requires Python 3 and Pillow."""

import argparse
import json
from io import BytesIO
from pathlib import Path
from zipfile import ZipFile

from PIL import Image, ImageChops, ImageColor


RESOURCES = Path(__file__).resolve().parents[1] / "src/main/resources"
PACK = RESOURCES / "resourcepack/cer_mekanized/resourcepack"
ASSETS = PACK / "assets/cer_mekanized"
TEXTURES = "mekanized/pack/resourcepack/assets/mekanized/textures"
PIGMENTS = {
    "aqua", "black", "blue", "brown", "cyan", "dark_red", "gray", "green",
    "light_blue", "light_gray", "lime", "magenta", "orange", "pink", "purple",
    "red", "white", "yellow",
}


def chemical_texture(name):
    if name.startswith("dirty_"):
        return "mek_chemical/slurry/dirty"
    if name.startswith("clean_"):
        return "mek_chemical/slurry/clean"
    if name in PIGMENTS:
        return "mek_chemical/pigment/base"
    if name in {"bio", "fungi"}:
        return f"mek_chemical/infuse_type/{name}"
    return "mek_chemical/infuse_type/base"  # Mekanized chemical tank gauge


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def bake(archive, key, texture, tint):
    icon_id = "resource/" + key.replace(":", "/")
    model = "cer_mekanized:item/" + icon_id
    source = BytesIO(archive.read(f"{TEXTURES}/{texture}.png"))
    with Image.open(source) as image:
        frame = image.convert("RGBA").crop((0, 0, image.width, image.width))
    if tint:
        color = ImageColor.getrgb(tint) + (255,)
        frame = ImageChops.multiply(frame, Image.new("RGBA", frame.size, color))
    path = ASSETS / "textures/item" / (icon_id + ".png")
    path.parent.mkdir(parents=True, exist_ok=True)
    frame.save(path)
    write_json(ASSETS / "items" / (icon_id + ".json"),
               {"model": {"type": "minecraft:model", "model": model}})
    write_json(ASSETS / "models/item" / (icon_id + ".json"),
               {"parent": "minecraft:item/generated", "textures": {"layer0": model}})
    return icon_id


def generate(jar):
    with ZipFile(jar) as archive:
        icons = []
        for row in archive.read("mekanized/chemicals.txt").decode().splitlines():
            if row.strip():
                name, tint = row.split()
                # The two colored infusion sprites already encode their material's color.
                color = None if name in {"bio", "fungi"} else tint
                icons.append(bake(archive, f"mekanized:{name}", chemical_texture(name), color))
        for row in archive.read("mekanized/fluids.txt").decode().splitlines():
            if row.strip():
                name, tint = row.split()
                base = "steam" if name == "steam" else "liquid"
                icons.append(bake(archive, f"mekanized:fluid/{name}", f"mek_liquid/{base}", tint))
        # MachineEngine's default fluid menu colors, and the green Mekanism energy sprite.
        icons.append(bake(archive, "machineengine:fluid/water", "mek_liquid/liquid", "#3F76E4"))
        icons.append(bake(archive, "machineengine:fluid/lava", "mek_liquid/liquid", "#E0641A"))
        icons.append(bake(archive, "machineengine:energy", "mek_liquid/energy", None))
        (RESOURCES / "mekanized-resource-icons.txt").write_text("\n".join(sorted(icons)) + "\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path, help="Mekanized plugin JAR with its built-in CraftEngine pack")
    generate(parser.parse_args().jar)
