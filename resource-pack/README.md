# BLAZECORE Resource Pack

Custom textures for every BLAZECORE custom item: uranium, formidi and platinum
ore, ingots, tools and armour; shard shop tools; sellwands; and BLAZE special
gear. Vanilla items are not changed.

## Files

| File | Use |
| --- | --- |
| `BLAZECORE-ResourcePack-1.6.1.zip` | Java Edition pack |
| `BLAZECORE-Bedrock-1.6.1.mcpack` | Bedrock / PE pack (Geyser) |
| `BLAZECORE/resource-pack/geyser/blazecore_mappings.json` | Geyser custom item mappings |

The Java pack is 54 KB. It is only downloaded when a player joins, so it does
not use server ticks or affect ping.

## Java Edition

1. Upload `BLAZECORE-ResourcePack-1.6.1.zip` to a direct-download URL
   (Dropbox, GitHub release, your own web host). A Discord link does not work.
2. Add these lines to `server.properties`:

   ```properties
   resource-pack=https://your-host/BLAZECORE-ResourcePack-1.6.1.zip
   resource-pack-sha1=<sha1 from the .sha1 file>
   resource-pack-prompt=BLAZECORE Custom Items
   require-resource-pack=false
   ```

3. Restart the server. The hash makes sure players get the correct file.

The same zip also works on Java 1.20 through 1.21.11. New versions use item
models, older versions use `custom_model_data`; both paths are in the pack.
Clients older than 1.20.2 show a "made for a newer version" warning but still
load the textures.

## Bedrock / PE (Geyser)

Bedrock cannot read `server.properties` resource packs. A Java server with
[Geyser](https://geysermc.org/) must serve the Bedrock pack itself:

1. Put `BLAZECORE-Bedrock-1.6.1.mcpack` into `plugins/Geyser-Spigot/packs/`.
2. Put `geyser/blazecore_mappings.json` into
   `plugins/Geyser-Spigot/custom_mappings/`.
3. Set `enable-custom-content: true` in the Geyser config.
4. Restart the server, then restart the Bedrock client.

Bedrock players then see the custom item icons and worn armour. Geyser maps the
1.21.4+ item models to the Bedrock pack.

## Rebuild

The pack is generated, not hand-edited:

```bash
python3 tools/generate_textures.py /path/to/1.21.11/client.jar
python3 tools/generate_models.py
python3 tools/generate_bedrock.py
python3 tools/package_packs.py
```

`generate_textures.py` needs Pillow (`pip install pillow`). It reads the vanilla
client jar only, and writes recoloured 16x16 item icons and 64x32 armour layers.

## Custom model data

| Item | Model data |
| --- | --- |
| Uranium / Formidi / Platinum ore | 1001 / 1002 / 1003 |
| Uranium ingot, Formidi scrap, Formidi ingot, Platinum ingot | 1004 - 1007 |
| Uranium gear | 1010 - 1018 |
| Formidi gear | 1020 - 1028 |
| Platinum gear | 1030 - 1038 |
| Shard sword, pickaxe, axe | 1050 - 1052 |
| Sellwand level 1, level 2 | 1060, 1061 |
| BLAZE helmet, chest, legs, boots, sword, axe | 1070 - 1075 |

Gear order: helmet, chestplate, leggings, boots, sword, pickaxe, axe, shovel, hoe.
