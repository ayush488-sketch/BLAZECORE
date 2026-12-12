#!/usr/bin/env python3
"""
BLAZECORE model generator.

Writes the 1.21.4+ item definitions, the item models, and the legacy
custom_model_data overrides that older Java clients use. Run it after
generate_textures.py:

    python3 generate_models.py
"""
import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
PACK = os.path.abspath(os.path.join(HERE, ".."))
ASSETS = os.path.join(PACK, "assets")

# slot -> (custom_model_data, parent model, base Java item, base item texture or block model)
GEAR_SLOTS = {
    "helmet": ("minecraft:item/generated", "netherite_helmet"),
    "chestplate": ("minecraft:item/generated", "netherite_chestplate"),
    "leggings": ("minecraft:item/generated", "netherite_leggings"),
    "boots": ("minecraft:item/generated", "netherite_boots"),
    "sword": ("minecraft:item/handheld", "netherite_sword"),
    "pickaxe": ("minecraft:item/handheld", "netherite_pickaxe"),
    "axe": ("minecraft:item/handheld", "netherite_axe"),
    "shovel": ("minecraft:item/handheld", "netherite_shovel"),
    "hoe": ("minecraft:item/handheld", "netherite_hoe"),
}
SLOT_ORDER = ["helmet", "chestplate", "leggings", "boots", "sword", "pickaxe", "axe", "shovel", "hoe"]

MODELS = {}  # model name -> custom_model_data


def add(model, cmd):
    MODELS[model] = cmd


# Ores.
for model, cmd in (("uranium_ore", 1001), ("formidi_ore", 1002), ("platinum_ore", 1003)):
    add(model, cmd)
# Ingots and scrap.
for model, cmd in (("uranium_ingot", 1004), ("formidi_scrap", 1005),
                   ("formidi_ingot", 1006), ("platinum_ingot", 1007)):
    add(model, cmd)
# Mineral gear.
for tier, base in (("uranium", 1010), ("formidi", 1020), ("platinum", 1030)):
    for index, slot in enumerate(SLOT_ORDER):
        add(tier + "_" + slot, base + index)
# Shard shop and special items.
for model, cmd in (("shard_sword", 1050), ("shard_pickaxe", 1051), ("shard_axe", 1052),
                   ("sellwand_1", 1060), ("sellwand_2", 1061),
                   ("blaze_helmet", 1070), ("blaze_chestplate", 1071),
                   ("blaze_leggings", 1072), ("blaze_boots", 1073),
                   ("blaze_sword", 1074), ("blaze_axe", 1075)):
    add(model, cmd)


def parent_for(model):
    if model.endswith(("sword", "pickaxe", "axe", "shovel", "hoe", "sellwand_1", "sellwand_2")):
        return "minecraft:item/handheld"
    return "minecraft:item/generated"


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as handle:
        json.dump(data, handle, indent=2)
        handle.write("\n")


def build():
    # 1.21.4+ item definitions.
    for model in MODELS:
        write(os.path.join(ASSETS, "blazecore", "items", model + ".json"),
              {"model": {"type": "minecraft:model", "model": "blazecore:item/" + model}})
        write(os.path.join(ASSETS, "blazecore", "models", "item", model + ".json"),
              {"parent": parent_for(model),
               "textures": {"layer0": "blazecore:item/" + model}})

    # Equipment assets for worn armour.
    for tier in ("uranium", "formidi", "platinum", "blaze"):
        write(os.path.join(ASSETS, "blazecore", "equipment", tier + ".json"),
              {"layers": {
                  "humanoid": [{"texture": "blazecore:" + tier}],
                  "humanoid_leggings": [{"texture": "blazecore:" + tier}],
              }})

    # Legacy overrides. One file per vanilla base item, holding every custom
    # variant that shares that base.
    bases = {}
    for model, cmd in MODELS.items():
        base = base_item_for(model)
        bases.setdefault(base, []).append((cmd, "blazecore:item/" + model))
    for base, variants in bases.items():
        data = legacy_base(base)
        data["overrides"] = [{"predicate": {"custom_model_data": cmd}, "model": target}
                             for cmd, target in sorted(variants)]
        write(os.path.join(ASSETS, "minecraft", "models", "item", base + ".json"), data)
    print("models:", len(MODELS), "legacy bases:", len(bases))


def base_item_for(model):
    if model.endswith("_ore"):
        return {"uranium": "deepslate_diamond_ore", "formidi": "deepslate_lapis_ore",
                "platinum": "ancient_debris"}[model.split("_")[0]]
    if model in ("uranium_ingot", "formidi_ingot", "platinum_ingot", "formidi_scrap"):
        return {"uranium_ingot": "iron_ingot", "formidi_ingot": "netherite_ingot",
                "platinum_ingot": "gold_ingot", "formidi_scrap": "netherite_scrap"}[model]
    if model.startswith("shard_"):
        return "netherite_" + model.split("_")[1]
    if model.startswith("sellwand_"):
        return "stick"
    if model.startswith("blaze_"):
        return "netherite_" + model.split("_")[1]
    return "netherite_" + model.split("_")[1]


def legacy_base(base):
    if base.endswith("_ore"):
        return {"parent": "minecraft:block/" + base}
    if base in ("deepslate_diamond_ore", "deepslate_lapis_ore", "ancient_debris"):
        return {"parent": "minecraft:block/" + base}
    parent = "minecraft:item/handheld" if base in (
        "netherite_sword", "netherite_pickaxe", "netherite_axe", "netherite_shovel",
        "netherite_hoe", "stick") else "minecraft:item/generated"
    return {"parent": parent, "textures": {"layer0": "minecraft:item/" + base}}


if __name__ == "__main__":
    build()
