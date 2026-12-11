import json
import math
import random
import struct
import zlib
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1] / "resource-pack"
PALETTES = {
    "uranium": ((15, 31, 48), (27, 73, 101), (37, 132, 174), (89, 207, 240), (207, 250, 255)),
    "formidi": ((27, 18, 38), (62, 37, 86), (119, 70, 165), (190, 126, 234), (238, 213, 255)),
    "platinum": ((40, 48, 57), (91, 105, 117), (166, 181, 193), (226, 238, 247), (255, 213, 121)),
}
GEAR = ("helmet", "chestplate", "leggings", "boots", "sword", "pickaxe", "axe", "shovel", "hoe")
ITEMS = {
    "uranium_ore": ("uranium", "ore", False),
    "formidi_ore": ("formidi", "ore", False),
    "platinum_ore": ("platinum", "ore", False),
    "uranium_ingot": ("uranium", "ingot", False),
    "formidi_scrap": ("formidi", "scrap", False),
    "formidi_ingot": ("formidi", "ingot", False),
    "platinum_ingot": ("platinum", "ingot", False),
}
for tier in ("uranium", "formidi", "platinum"):
    for gear in GEAR:
        ITEMS[f"{tier}_{gear}"] = (tier, gear, gear not in ("helmet", "chestplate", "leggings", "boots"))


def write_png(path, width, height, pixels):
    def chunk(tag, data):
        body = tag + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    raw = b"".join(b"\0" + bytes(channel for pixel in row for channel in pixel) for row in pixels)
    data = b"\x89PNG\r\n\x1a\n"
    data += chunk(b"IHDR", struct.pack(">2I5B", width, height, 8, 6, 0, 0, 0))
    data += chunk(b"IDAT", zlib.compress(raw, 9))
    data += chunk(b"IEND", b"")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)


def canvas(width=16, height=16):
    return [[(0, 0, 0, 0) for _ in range(width)] for _ in range(height)]


def polygon(image, points, color):
    height, width = len(image), len(image[0])
    for y in range(max(0, min(p[1] for p in points)), min(height, max(p[1] for p in points) + 1)):
        intersections = []
        for index, (x1, y1) in enumerate(points):
            x2, y2 = points[(index + 1) % len(points)]
            if y1 == y2 or y < min(y1, y2) or y >= max(y1, y2):
                continue
            intersections.append(x1 + (y - y1) * (x2 - x1) / (y2 - y1))
        intersections.sort()
        for index in range(0, len(intersections), 2):
            left = max(0, math.ceil(intersections[index]))
            right = min(width - 1, math.floor(intersections[index + 1]))
            for x in range(left, right + 1):
                image[y][x] = (*color, 255)


def line(image, start, end, color, thickness=1):
    x1, y1 = start
    x2, y2 = end
    dx, dy = abs(x2 - x1), -abs(y2 - y1)
    sx, sy = (1 if x1 < x2 else -1), (1 if y1 < y2 else -1)
    error = dx + dy
    while True:
        for oy in range(-(thickness // 2), thickness // 2 + 1):
            for ox in range(-(thickness // 2), thickness // 2 + 1):
                x, y = x1 + ox, y1 + oy
                if 0 <= y < len(image) and 0 <= x < len(image[0]):
                    image[y][x] = (*color, 255)
        if x1 == x2 and y1 == y2:
            break
        twice = 2 * error
        if twice >= dy:
            error += dy
            x1 += sx
        if twice <= dx:
            error += dx
            y1 += sy


def icon(tier, kind, seed):
    colors = PALETTES[tier]
    image = canvas()
    rng = random.Random(seed)
    if kind == "ore":
        rock = ((34, 39, 43), (48, 55, 60), (64, 71, 76))
        for y in range(16):
            for x in range(16):
                shade = (x // 3 + y // 2 + rng.randrange(3)) % len(rock)
                image[y][x] = (*rock[shade], 255)
        for x, y in ((4, 4), (5, 5), (10, 4), (11, 5), (7, 9), (8, 10), (12, 12)):
            image[y][x] = (*colors[2], 255)
            if x + 1 < 16:
                image[y][x + 1] = (*colors[3], 255)
            if y + 1 < 16:
                image[y + 1][x] = (*colors[1], 255)
        return image
    if kind in ("ingot", "scrap"):
        shape = [(1, 7), (4, 3), (12, 3), (15, 7), (11, 13), (3, 12)] if kind == "ingot" else [
            (2, 5), (6, 2), (9, 5), (14, 4), (13, 9), (10, 13), (5, 11), (3, 14)
        ]
        polygon(image, shape, colors[0])
        inner = [(x + (1 if x < 8 else -1), y + (1 if y < 8 else -1)) for x, y in shape]
        polygon(image, inner, colors[2])
        line(image, (4, 6), (11, 5), colors[4], 2)
        line(image, (5, 9), (10, 10), colors[1], 2)
        return image
    if kind == "helmet":
        outline = [(2, 7), (2, 4), (5, 1), (11, 1), (14, 4), (14, 7), (12, 8), (12, 14), (4, 14), (4, 8)]
        inset = [(4, 6), (5, 3), (11, 3), (12, 6), (11, 7), (11, 12), (5, 12), (5, 7)]
    elif kind == "chestplate":
        outline = [(2, 3), (6, 1), (8, 3), (10, 1), (14, 3), (15, 7), (12, 8), (12, 15), (4, 15), (4, 8), (1, 7)]
        inset = [(4, 4), (6, 3), (8, 5), (10, 3), (12, 4), (13, 7), (10, 8), (10, 13), (6, 13), (6, 8), (3, 7)]
    elif kind == "leggings":
        outline = [(2, 1), (14, 1), (13, 7), (11, 8), (10, 15), (7, 15), (7, 9), (5, 9), (4, 15), (1, 15), (2, 8)]
        inset = [(4, 3), (12, 3), (11, 7), (9, 8), (8, 13), (8, 8), (6, 7), (4, 8)]
    elif kind == "boots":
        outline = [(2, 4), (7, 4), (7, 10), (9, 11), (14, 11), (14, 14), (8, 15), (2, 14)]
        inset = [(4, 6), (6, 6), (6, 11), (9, 13), (12, 13), (8, 13), (4, 12)]
    elif kind == "sword":
        line(image, (3, 13), (12, 4), colors[0], 5)
        line(image, (4, 11), (11, 4), colors[2], 3)
        line(image, (8, 5), (12, 4), colors[4], 1)
        line(image, (3, 10), (9, 16), colors[0], 2)
        line(image, (2, 12), (7, 7), colors[1], 2)
        return image
    elif kind == "pickaxe":
        line(image, (3, 5), (13, 5), colors[0], 4)
        line(image, (4, 5), (12, 5), colors[3], 2)
        line(image, (8, 5), (6, 14), colors[1], 2)
        line(image, (9, 6), (7, 14), colors[2], 1)
        return image
    elif kind == "axe":
        polygon(image, [(3, 2), (8, 2), (9, 4), (7, 6), (9, 9), (5, 8), (2, 6)], colors[0])
        polygon(image, [(4, 3), (7, 3), (7, 5), (5, 6), (3, 5)], colors[3])
        line(image, (8, 5), (6, 14), colors[1], 2)
        return image
    elif kind == "shovel":
        polygon(image, [(5, 1), (10, 2), (11, 6), (8, 8), (4, 6)], colors[0])
        polygon(image, [(6, 2), (9, 3), (9, 5), (6, 6)], colors[3])
        line(image, (7, 7), (5, 15), colors[1], 2)
        return image
    else:
        line(image, (3, 4), (12, 4), colors[0], 3)
        line(image, (4, 3), (11, 3), colors[3], 2)
        line(image, (8, 4), (6, 14), colors[1], 2)
        line(image, (8, 4), (13, 7), colors[2], 2)
        return image
    polygon(image, outline, colors[0])
    polygon(image, inset, colors[2])
    line(image, (5, 4), (10, 4), colors[4], 1)
    line(image, (6, 9), (9, 9), colors[1], 1)
    return image


def armor_texture(tier, seed):
    colors = PALETTES[tier]
    rng = random.Random(seed)
    image = []
    for y in range(32):
        row = []
        for x in range(64):
            shade = (x // 4 + y // 3 + (1 if (x + y) % 7 == 0 else 0)) % 4
            color = colors[shade + 1]
            if rng.randrange(13) == 0:
                color = colors[4]
            row.append((*color, 255))
        image.append(row)
    return image


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def main():
    write_json(ROOT / "pack.mcmeta", {
        "pack": {
            "pack_format": 75,
            "description": "BLAZECORE custom item textures (Minecraft 1.21.11)"
        }
    })
    for index, (name, (tier, kind, handheld)) in enumerate(ITEMS.items()):
        item_definition = {
            "model": {
                "type": "minecraft:model",
                "model": f"blazecore:item/{name}"
            }
        }
        write_json(ROOT / "assets/blazecore/items" / f"{name}.json", item_definition)
        write_json(ROOT / "assets/blazecore/models/item" / f"{name}.json", {
            "parent": "minecraft:item/handheld" if handheld else "minecraft:item/generated",
            "textures": {"layer0": f"blazecore:item/{name}"}
        })
        write_png(ROOT / "assets/blazecore/textures/item" / f"{name}.png",
                  16, 16, icon(tier, kind, 100 + index))

    for index, tier in enumerate(("uranium", "formidi", "platinum")):
        write_json(ROOT / "assets/blazecore/equipment" / f"{tier}.json", {
            "layers": {
                "humanoid": [{"texture": f"blazecore:{tier}"}],
                "humanoid_leggings": [{"texture": f"blazecore:{tier}"}]
            }
        })
        write_png(ROOT / "assets/blazecore/textures/entity/equipment/humanoid" / f"{tier}.png",
                  64, 32, armor_texture(tier, 200 + index))
        write_png(ROOT / "assets/blazecore/textures/entity/equipment/humanoid_leggings" / f"{tier}.png",
                  64, 32, armor_texture(tier, 300 + index))


if __name__ == "__main__":
    main()
