#!/usr/bin/env python3
"""
BLAZECORE texture generator.

Builds every custom item icon and worn-armour layer from the vanilla 1.21.11
sprites, recoloured into the BLAZECORE palettes. Requires a vanilla client jar:

    python3 generate_textures.py /path/to/1.21.11/client.jar

The jar is only read, never copied into the pack. Output goes to
../assets/blazecore/textures.
"""
import io
import os
import sys
import zipfile

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
PACK = os.path.abspath(os.path.join(HERE, ".."))
TEX = os.path.join(PACK, "assets", "blazecore", "textures")

# Dark -> light ramps. Each ramp is used for the whole sprite, so the vanilla
# shading survives and every tier keeps a readable silhouette.
PALETTES = {
    "uranium": (["#071522", "#102e45", "#1a4f70", "#2b82a8", "#7fe3ff"], "#d6fbff"),
    "formidi": (["#150820", "#301047", "#521c70", "#8232a3", "#d97bf5"], "#ffc4ff"),
    "platinum": (["#26262c", "#4c4c57", "#7b7b87", "#b3b3bf", "#f2f2fa"], "#ffffff"),
    "shard": (["#04211f", "#0a403b", "#0f6a5e", "#17a08a", "#5cf5df"], "#d2fff8"),
    "blaze": (["#240703", "#521405", "#85270a", "#c24710", "#ffb02e"], "#fff3a8"),
    "sellwand": (["#241805", "#523708", "#8c5e12", "#c9901f", "#ffe066"], "#fffbe0"),
    "crimson": (["#24040d", "#52081c", "#8c1030", "#c41e46", "#ff7b93"], "#ffd6de"),
}

GEAR = ["helmet", "chestplate", "leggings", "boots", "sword", "pickaxe", "axe", "shovel", "hoe"]
VANILLA_ITEM = {
    "sword": "netherite_sword", "pickaxe": "netherite_pickaxe", "axe": "netherite_axe",
    "shovel": "netherite_shovel", "hoe": "netherite_hoe", "helmet": "netherite_helmet",
    "chestplate": "netherite_chestplate", "leggings": "netherite_leggings",
    "boots": "netherite_boots",
}
INGOT_SOURCE = {
    "uranium_ingot": "iron_ingot",
    "formidi_ingot": "netherite_ingot",
    "platinum_ingot": "gold_ingot",
    "formidi_scrap": "netherite_scrap",
}


def read_vanilla(jar, path):
    with zipfile.ZipFile(jar) as zf:
        return Image.open(io.BytesIO(zf.read(path))).convert("RGBA")


def luminance(pixel):
    r, g, b = pixel[0], pixel[1], pixel[2]
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def recolor(image, ramp, accent, accent_ratio=0.0):
    ramp = [tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) for c in ramp]
    accent = tuple(int(accent[i:i + 2], 16) for i in (1, 3, 5))
    pixels = image.load()
    values = [luminance(pixels[x, y]) for y in range(image.height)
              for x in range(image.width) if pixels[x, y][3] > 8]
    if not values:
        return image
    values.sort()
    low = values[int(len(values) * 0.03)]
    high = values[min(len(values) - 1, int(len(values) * 0.97))]
    span = max(1.0, high - low)
    accent_cut = 1.0 - accent_ratio
    for y in range(image.height):
        for x in range(image.width):
            pixel = pixels[x, y]
            if pixel[3] <= 8:
                continue
            t = min(1.0, max(0.0, (luminance(pixel) - low) / span))
            color = accent if t >= accent_cut else ramp[min(4, int(t * 5))]
            pixels[x, y] = (color[0], color[1], color[2], pixel[3])
    return image


def save_icon(image, name):
    out = os.path.join(TEX, "item", name + ".png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    image.save(out, optimize=True)


def save_layer(image, kind, name):
    out = os.path.join(TEX, "entity", "equipment", kind, name + ".png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    image.save(out, optimize=True)


def build(jar):
    item_path = "assets/minecraft/textures/item/"
    equip_path = "assets/minecraft/textures/entity/equipment/"

    # Mineral tiers: tools, armour icons and worn armour.
    for tier in ("uranium", "formidi", "platinum"):
        ramp, accent = PALETTES[tier]
        for slot in GEAR:
            icon = read_vanilla(jar, item_path + VANILLA_ITEM[slot] + ".png")
            save_icon(recolor(icon, ramp, accent, 0.05), tier + "_" + slot)
        for kind in ("humanoid", "humanoid_leggings"):
            layer = read_vanilla(jar, equip_path + kind + "/netherite.png")
            save_layer(recolor(layer, ramp, accent, 0.02), kind, tier)

    # Ingots and scrap.
    for name, source in INGOT_SOURCE.items():
        tier = name.split("_")[0]
        ramp, accent = PALETTES[tier]
        icon = read_vanilla(jar, item_path + source + ".png")
        save_icon(recolor(icon, ramp, accent, 0.08), name)

    # Shard shop tools.
    ramp, accent = PALETTES["shard"]
    for name, source in (("shard_sword", "netherite_sword"),
                         ("shard_pickaxe", "netherite_pickaxe"),
                         ("shard_axe", "netherite_axe")):
        icon = read_vanilla(jar, item_path + source + ".png")
        save_icon(recolor(icon, ramp, accent, 0.10), name)

    # Sellwands.
    for name, palette in (("sellwand_1", "sellwand"), ("sellwand_2", "crimson")):
        ramp, accent = PALETTES[palette]
        icon = read_vanilla(jar, item_path + "stick.png")
        save_icon(recolor(icon, ramp, accent, 0.14), name)

    # Blaze special gear.
    ramp, accent = PALETTES["blaze"]
    for slot in ("helmet", "chestplate", "leggings", "boots", "sword", "axe"):
        icon = read_vanilla(jar, item_path + VANILLA_ITEM[slot] + ".png")
        save_icon(recolor(icon, ramp, accent, 0.06), "blaze_" + slot)
    for kind in ("humanoid", "humanoid_leggings"):
        layer = read_vanilla(jar, equip_path + kind + "/netherite.png")
        save_layer(recolor(layer, ramp, accent, 0.02), kind, "blaze")

    print("textures written to", TEX)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("usage: generate_textures.py <1.21.11 client.jar>")
    build(sys.argv[1])
