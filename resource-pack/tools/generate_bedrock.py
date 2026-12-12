#!/usr/bin/env python3
"""
Bedrock / PE pack + Geyser custom item mappings for BLAZECORE.

Run after generate_textures.py and generate_models.py:

    python3 generate_bedrock.py

Output: ../../resource-pack-bedrock  (zip it as .mcpack for Bedrock/PE)
"""
import json
import os
import shutil
import uuid

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
PACK = os.path.abspath(os.path.join(HERE, ".."))
OUT = os.path.abspath(os.path.join(PACK, "..", "resource-pack-bedrock"))
ITEM_TEX = os.path.join(PACK, "assets", "blazecore", "textures", "item")

# model -> (legacy custom_model_data, Java base item, handheld?)
ITEMS = {
    "uranium_ore": (1001, "deepslate_diamond_ore", False),
    "formidi_ore": (1002, "deepslate_lapis_ore", False),
    "platinum_ore": (1003, "ancient_debris", False),
    "uranium_ingot": (1004, "iron_ingot", False),
    "formidi_scrap": (1005, "netherite_scrap", False),
    "formidi_ingot": (1006, "netherite_ingot", False),
    "platinum_ingot": (1007, "gold_ingot", False),
    "shard_sword": (1050, "netherite_sword", True),
    "shard_pickaxe": (1051, "netherite_pickaxe", True),
    "shard_axe": (1052, "netherite_axe", True),
    "sellwand_1": (1060, "stick", True),
    "sellwand_2": (1061, "stick", True),
    "blaze_helmet": (1070, "netherite_helmet", False),
    "blaze_chestplate": (1071, "netherite_chestplate", False),
    "blaze_leggings": (1072, "netherite_leggings", False),
    "blaze_boots": (1073, "netherite_boots", False),
    "blaze_sword": (1074, "netherite_sword", True),
    "blaze_axe": (1075, "netherite_axe", True),
}
SLOTS = ["helmet", "chestplate", "leggings", "boots", "sword", "pickaxe", "axe", "shovel", "hoe"]
for tier, base in (("uranium", 1010), ("formidi", 1020), ("platinum", 1030)):
    for index, slot in enumerate(SLOTS):
        ITEMS[tier + "_" + slot] = (base + index, "netherite_" + slot, slot in SLOTS[4:])

ARMOR = {"helmet", "chestplate", "leggings", "boots"}


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as handle:
        json.dump(data, handle, indent=2)
        handle.write("\n")


def build():
    if os.path.isdir(OUT):
        shutil.rmtree(OUT)
    os.makedirs(os.path.join(OUT, "textures", "items"), exist_ok=True)

    item_data = {}
    mapping_items = {}
    for model, (cmd, java_item, handheld) in ITEMS.items():
        source = os.path.join(ITEM_TEX, model + ".png")
        shutil.copyfile(source, os.path.join(OUT, "textures", "items", model + ".png"))
        icon = "blazecore:" + model
        item_data[icon] = {"textures": "textures/items/" + model}

        slot = model.split("_", 1)[1] if model.split("_", 1)[0] in ("uranium", "formidi", "platinum", "blaze") else ""
        options = {"icon": icon, "creative_category": "equipment" if slot in ARMOR else "items"}
        if handheld:
            options["display_handheld"] = True
        mapping_items.setdefault("minecraft:" + java_item, []).append({
            "type": "definition",
            "model": "blazecore:" + model,
            "bedrock_identifier": icon,
            "bedrock_options": options,
        })

    write(os.path.join(OUT, "textures", "item_texture.json"), {
        "resource_pack_name": "blazecore",
        "texture_name": "atlas.items",
        "texture_data": item_data,
    })
    write(os.path.join(OUT, "manifest.json"), {
        "format_version": 2,
        "header": {
            "name": "BLAZECORE Custom Items",
            "description": "Custom items and armour for BLAZECORE (Bedrock/PE)",
            "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, "blazecore:bedrock:pack")),
            "version": [1, 6, 1],
            "min_engine_version": [1, 20, 0],
        },
        "modules": [{
            "type": "resources",
            "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, "blazecore:bedrock:resources")),
            "version": [1, 6, 1],
        }],
    })
    write(os.path.join(PACK, "geyser", "blazecore_mappings.json"), {
        "format_version": 2,
        "items": mapping_items,
    })

    # Pack icon: two signature weapons on a dark plate.
    icon = Image.new("RGBA", (256, 256), (16, 18, 24, 255))
    draw = ImageDraw.Draw(icon)
    for y in range(256):
        shade = int(20 + y * 0.12)
        draw.line([(0, y), (256, y)], fill=(shade, shade + 6, shade + 16, 255))
    for name, pos in (("uranium_sword", (36, 28)), ("shard_sword", (136, 28)),
                      ("blaze_sword", (36, 128)), ("platinum_pickaxe", (136, 128))):
        sprite = Image.open(os.path.join(ITEM_TEX, name + ".png")).convert("RGBA")
        icon.alpha_composite(sprite.resize((96, 96), Image.NEAREST), pos)
    icon.save(os.path.join(OUT, "pack_icon.png"), optimize=True)
    print("bedrock pack:", OUT, "items:", len(ITEMS))


if __name__ == "__main__":
    build()
