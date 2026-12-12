#!/usr/bin/env python3
"""
Packages the Java resource pack and the Bedrock/PE pack.

    python3 package_packs.py

Writes BLAZECORE-ResourcePack-<version>.zip and BLAZECORE-Bedrock-<version>.mcpack
into the repository root, plus a .sha1 file for server.properties.
"""
import hashlib
import os
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
PACK = os.path.abspath(os.path.join(HERE, ".."))
REPO = os.path.abspath(os.path.join(PACK, ".."))
ROOT = os.path.dirname(REPO)  # download folder, outside the repository
BEDROCK = os.path.abspath(os.path.join(REPO, "resource-pack-bedrock"))
VERSION = "1.6.1"

SKIP = {".DS_Store"}


def zip_tree(source, target, extra_root=None):
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for folder, _, files in os.walk(source):
            for name in sorted(files):
                if name in SKIP:
                    continue
                path = os.path.join(folder, name)
                arcname = os.path.relpath(path, source)
                if extra_root:
                    arcname = os.path.join(extra_root, arcname)
                zf.write(path, arcname.replace(os.sep, "/"))


def main():
    java_zip = os.path.join(ROOT, "BLAZECORE-ResourcePack-%s.zip" % VERSION)
    bedrock_pack = os.path.join(ROOT, "BLAZECORE-Bedrock-%s.mcpack" % VERSION)

    # Java pack: pack.mcmeta must be at the archive root.
    with zipfile.ZipFile(java_zip, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        zf.write(os.path.join(PACK, "pack.mcmeta"), "pack.mcmeta")
        for folder, _, files in os.walk(os.path.join(PACK, "assets")):
            for name in sorted(files):
                path = os.path.join(folder, name)
                zf.write(path, os.path.relpath(path, PACK).replace(os.sep, "/"))

    zip_tree(BEDROCK, bedrock_pack)

    with open(java_zip, "rb") as handle:
        digest = hashlib.sha1(handle.read()).hexdigest()
    with open(java_zip + ".sha1", "w", encoding="utf-8") as handle:
        handle.write(digest + "  " + os.path.basename(java_zip) + "\n")

    print("java pack :", java_zip, os.path.getsize(java_zip), "bytes")
    print("sha1      :", digest)
    print("bedrock   :", bedrock_pack, os.path.getsize(bedrock_pack), "bytes")


if __name__ == "__main__":
    main()
