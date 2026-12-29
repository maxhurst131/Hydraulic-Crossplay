#!/usr/bin/env python3
"""Check generated Hydraulic packs, optionally against a decoded StartGame/ItemComponent trace."""
from __future__ import annotations

import argparse
from hashlib import md5, sha256
import json
from pathlib import Path
import struct
import re
from uuid import UUID
from zipfile import ZipFile, BadZipFile


def field(digest, name):
    data = name.encode("utf8")
    digest.update(struct.pack(">I", len(data)))
    digest.update(data)


def atlas_paths(node):
    if isinstance(node, str):
        yield node
    elif isinstance(node, dict):
        if "path" in node:
            yield node["path"]
        if "variations" in node:
            yield from atlas_paths(node["variations"])
    elif isinstance(node, list):
        for option in node:
            yield from atlas_paths(option)


class Audit:
    def __init__(self):
        self.errors, self.notices = [], []
        self.ids, self.geometry, self.culling, self.paths = set(), set(), set(), {}
        self.atlas = {"terrain": {}, "item": {}}
        self.summary = {}
        self.attachables, self.controllers = {}, set()
        self.sound_events = {}
        self.actors, self.actor_skins, self.actor_models = {}, {}, {}
        self.actor_clips, self.actor_render, self.unavailable_actors = {}, {}, {}
        self.confirmed_terrain = set()
        self.confirmed_native = set()
        self.unconfirmed_native = {}
        paths = Path(__file__).with_name("texture-aliases.json")
        if not paths.is_file():
            paths = Path(__file__).resolve().parents[1] / "shared/src/main/resources/hydraulic/texture-aliases.json"
        self.native_reference = json.loads(paths.read_text(encoding="utf-8")) if paths.is_file() else {}
        self.native_paths = {"textures/" + name for name in self.native_reference.get("paths", [])}
        reference = Path(__file__).with_name("vanilla-terrain.json")
        self.reference = json.loads(reference.read_text(encoding="utf-8")) if reference.is_file() else {}
        self.vanilla_terrain = frozenset(self.reference.get("keys", []))

    def actor_file(self, stem, name, doc):
        """Only inspect Hydraulic's own generated entities. Leave other packs' formats alone."""
        if "/hydraulic/actor_" not in name:
            return
        if len(name) >= 80:
            self.errors.append(f"{stem} entity path exceeds Geyser's 79 character recommendation {name}")
        def put(dest, key, value):
            if key in dest:
                self.errors.append(f"{stem} duplicates {key}")
            dest[key] = value
        if name.startswith("entity/"):
            actor = doc["minecraft:client_entity"]["description"]
            put(self.actors, actor["identifier"], actor)
        if name.startswith("models/entity/"):
            for model in doc["minecraft:geometry"]:
                put(self.actor_models, model["description"]["identifier"], model)
        if name.startswith("animations/"):
            for key, clip in doc["animations"].items():
                put(self.actor_clips, key, clip)
        if name.startswith("render_controllers/"):
            for key, controller in doc["render_controllers"].items():
                put(self.actor_render, key, controller)

    def actor_geometry(self, geo, skin_paths):
        model = self.actor_models[geo]
        desc = model["description"]
        for path in skin_paths:
            width, height = self.actor_skins[path]
            if not (0 < width <= 8192 and 0 < height <= 8192
                    and width * desc["texture_height"] == height * desc["texture_width"]):
                raise ValueError("skin and geometry aspect ratio")
        parents = {bone["name"]: bone.get("parent") for bone in model["bones"]}
        if len(parents) != len(model["bones"]) or not any(b.get("cubes") for b in model["bones"]):
            raise ValueError("duplicate bones or no cubes")
        for name in parents:
            seen = set()
            while name is not None:
                if name in seen or name not in parents or len(seen) >= 128:
                    raise ValueError(f"invalid bone hierarchy at {name}")
                seen.add(name)
                name = parents[name]
        return set(parents)

    def check_actors(self):
        models, clips, controllers, skins = set(), set(), set(), set()
        for ident, actor in self.actors.items():
            try:
                tag = ident.replace(":", ".")
                if not re.fullmatch(r"hydraulic:actor_[0-9a-f]{32}", ident):
                    raise ValueError("invalid actor identifier")
                geo = actor["geometry"]["default"]
                texture = "textures/entity/" + ident.replace(":", "/")
                renderer = "controller.render." + tag
                models.add(geo)
                controllers.add(renderer)
                if geo != "geometry." + tag or actor["render_controllers"] != [renderer]:
                    raise ValueError("incorrect geometry or render controller")
                baby = "baby" in actor["geometry"]
                baby_texture = "baby" in actor["textures"]
                count = len(actor["textures"]) - int(baby_texture)
                if not 1 <= count <= 16 or (baby_texture and not baby):
                    raise ValueError("invalid actor variant count or baby skin")
                aliases = ["default"] + [f"v{i}" for i in range(1, count)]
                textures = {key: texture + ("" if key == "default" else "_" + key) for key in aliases}
                paths = [path + ".png" for path in textures.values()]
                shapes = {"default": geo}
                skins.update(paths)
                parents = self.actor_geometry(geo, paths)
                bindings = {"geometry": "Geometry.default", "materials": [{"*": "Material.default"}]}
                choice = "Texture.default"
                if count > 1:
                    bindings["arrays"] = {"textures": {"Array.variants": ["Texture." + alias for alias in aliases]}}
                    choice = f"Array.variants[math.clamp(query.variant, 0, {count - 1})]"
                if baby:
                    shapes["baby"] = geo + "_baby"
                    models.add(shapes["baby"])
                    bindings["geometry"] = "query.is_baby ? Geometry.baby : Geometry.default"
                    if baby_texture:
                        textures["baby"] = texture + "_baby"
                        choice = "query.is_baby ? Texture.baby : " + choice
                        paths = [textures["baby"] + ".png"]
                        skins.update(paths)
                    parents &= self.actor_geometry(shapes["baby"], paths)
                bindings["textures"] = [choice]
                if actor["geometry"] != shapes or actor["textures"] != textures or self.actor_render[renderer] != bindings:
                    raise ValueError("render controller bindings")
                if actor["materials"]["default"] != "entity_alphatest":
                    raise ValueError("missing actor material")
                aliases = actor.get("animations", {})
                scripts = actor.get("scripts", {}).get("animate", [])
                if len(scripts) != len(aliases) or any(len(node) != 1 for node in scripts):
                    raise ValueError("script count")
                if {key for node in scripts for key in node} != set(aliases):
                    raise ValueError("unmatched animation triggers")
                for action, key in aliases.items():
                    if action not in {"walk", "idle", "fly", "swim"} or key != f"animation.{tag}.{action}":
                        raise ValueError(f"invalid clip binding {action}")
                    clips.add(key)
                    clip = self.actor_clips[key]
                    if clip["loop"] is not True or not clip["bones"] or not set(clip["bones"]) <= set(parents):
                        raise ValueError(f"unmatched tracks in {key}")
            except (KeyError, ValueError, TypeError, AttributeError) as error:
                self.errors.append(f"Actor {ident} invalid reference or structure · {error}")
        for names, registry in ((models, self.actor_models), (controllers, self.actor_render),
                                (clips, self.actor_clips), (skins, self.actor_skins)):
            for key in registry.keys() - names:
                self.errors.append(f"Unreferenced actor resource {key}")

    def actor_wire(self, trace, filename):
        registered = trace.get("registeredActors", [])
        spawned = trace.get("spawnedActors", {})
        unavailable = trace.get("unavailableActors", {})
        if registered or trace.get("actorRegistryCaptured"):
            if len(set(registered)) != len(registered):
                self.errors.append(f"{filename} duplicate actor registrations")
            for actor in set(registered) ^ self.actors.keys():
                self.errors.append(f"{filename} registry and packs disagree on {actor}")
        for java, bedrock in spawned.items():
            digest = md5(java.encode("utf-8"), usedforsecurity=False).digest()
            expected = "hydraulic:actor_" + UUID(bytes=digest, version=3).hex
            if bedrock != expected or bedrock not in registered or bedrock not in self.actors or java in unavailable:
                self.errors.append(f"{filename} inconsistent spawn {java} as {bedrock}")
        for java, reason in unavailable.items():
            self.unavailable_actors[java] = reason

    def pack(self, path):
        stem = path.stem
        with ZipFile(path) as z:
            names = z.namelist()
            if not names or names[-1] != "manifest.json" or len(set(names)) != len(names):
                raise ValueError("missing final manifest or duplicate file")
            digest = sha256()
            geos, images, gear, audio, events = 0, 0, 0, 0, 0
            for name in names:
                if name.startswith("/") or ".." in name.split("/") or "\\" in name:
                    raise ValueError("invalid entry name " + name)
                data = z.read(name)  # also checks the ZIP entry CRC
                if name.endswith(".json"):
                    doc = json.loads(data)
                    self.actor_file(stem, name, doc)
                    if name.startswith("models/") and isinstance(doc, dict):
                        for geo in doc.get("minecraft:geometry", []):
                            key = geo["description"]["identifier"]
                            if key in self.geometry:
                                self.errors.append(f"{stem} duplicates geometry {key}")
                            self.geometry.add(key)
                            geos += 1
                    if name.startswith("render_controllers/"):
                        self.controllers.update(doc.get("render_controllers", {}))
                    if name.startswith("attachables/"):
                        attachment = doc["minecraft:attachable"]["description"]
                        key = attachment["identifier"]
                        if key in self.attachables:
                            self.errors.append(f"{stem} duplicates attachable {key}")
                        if attachment.get("item") and key not in attachment["item"]:
                            self.errors.append(f"{stem} mismatched item predicate for {key}")
                        if not attachment.get("geometry", {}).get("default"):
                            self.errors.append(f"{stem} missing default geometry for {key}")
                        if not attachment.get("textures", {}).get("default"):
                            self.errors.append(f"{stem} missing default texture for {key}")
                        self.attachables[key] = attachment
                        gear += 1
                    if name == "sounds/sound_definitions.json":
                        for key, definition in doc["sound_definitions"].items():
                            if key in self.sound_events:
                                self.errors.append(f"{stem} duplicates sound event {key}")
                            samples = definition.get("sounds", [])
                            if not samples:
                                self.errors.append(f"{stem} empty sound event {key}")
                            for sample in samples:
                                path = sample["name"] if isinstance(sample, dict) else sample
                                if not path.startswith("sounds/hydraulic/") or path + ".ogg" not in z.NameToInfo:
                                    self.errors.append(f"{stem} sound {key} missing sample {path}")
                                if isinstance(sample, dict) and (sample.get("weight", 1) < 1 or
                                        sample.get("volume", 1) < 0 or sample.get("pitch", 1) <= 0):
                                    self.errors.append(f"{stem} invalid sound settings for {key}")
                            self.sound_events[key] = stem
                            events += 1
                    if name.startswith("block_culling/"):
                        self.culling.add(doc["minecraft:block_culling_rules"]["description"]["identifier"])
                    for kind in self.atlas:
                        if name == f"textures/{kind}_texture.json":
                            for key, value in doc["texture_data"].items():
                                entry = list(atlas_paths(value["textures"]))
                                if key in self.atlas[kind] and self.atlas[kind][key] != entry:
                                    self.errors.append(f"{stem} conflicts on {kind} texture {key}")
                                self.atlas[kind][key] = entry
                if name.endswith(".png"):
                    if data[:8] != b"\x89PNG\r\n\x1a\n" or not all(struct.unpack(">II", data[16:24])):
                        self.errors.append(f"{stem} invalid PNG {name}")
                    if name.startswith("textures/entity/hydraulic/actor_"):
                        self.actor_skins[name] = struct.unpack(">II", data[16:24])
                    images += 1
                if name.endswith(".ogg"):
                    if not data.startswith(b"OggS"):
                        self.errors.append(f"{stem} invalid audio container {name}")
                    audio += 1
                if (name.startswith(("models/", "textures/", "attachables/")) or name.endswith(".ogg")) and name not in (
                        "textures/terrain_texture.json", "textures/item_texture.json", "textures/flipbook_textures.json",
                        "textures/textures_list.json"):
                    previous = self.paths.setdefault(name, (stem, sha256(data).digest()))
                    if previous[1] != sha256(data).digest():
                        self.errors.append(f"{stem} and {previous[0]} have different assets at {name}")
                if name == "manifest.json":
                    header = doc["header"]
                    field(digest, header["uuid"])
                    hashed = digest.digest()
                    version = [3, *struct.unpack(">HH", hashed[:4])]
                    digest = sha256(hashed)
                    if not any(m["type"] == "resources" for m in doc["modules"]):
                        raise ValueError("resources module absent")
                    for module in [header, *doc["modules"]]:
                        uid = str(UUID(module["uuid"]))
                        if uid in self.ids or module["version"] != version:
                            raise ValueError("duplicate UUID or inconsistent manifest version")
                        self.ids.add(uid)
                field(digest, name)
                digest.update(sha256(data).digest())
            if z.comment != ("hydraulic-3:" + digest.hexdigest()).encode():
                raise ValueError("invalid archive checksum")
            self.summary[stem] = dict(entries=len(names), images=images, geometries=geos, attachables=gear, version=version,
                                      audio=audio, soundEvents=events)

    def textures(self):
        for key, attachment in self.attachables.items():
            for ref in attachment.get("textures", {}).values():
                if ref in ("textures/misc/enchanted_actor_glint", "textures/misc/enchanted_item_glint"):
                    continue
                if ref not in self.paths and ref + ".png" not in self.paths and ref + ".tga" not in self.paths:
                    self.errors.append(f"Attachable {key} missing texture {ref}")
            for controller in attachment.get("render_controllers", []):
                if controller != "controller.render.armor" and controller not in self.controllers:
                    self.errors.append(f"Attachable {key} missing render controller {controller}")
        for kind, atlas in self.atlas.items():
            for key, refs in atlas.items():
                for ref in refs:
                    if ref in self.paths or ref + ".png" in self.paths or ref + ".tga" in self.paths:
                        continue
                    if key.startswith("hydraulic:") and ref in self.native_paths:
                        self.confirmed_native.add(ref)
                        continue
                    if key.startswith(("hydraulic:block/", "hydraulic:item/")):
                        # The optional built-in mapping inventory spans several game versions.
                        # Complain only if a client trace actually uses a missing reference.
                        self.unconfirmed_native.setdefault(key, set()).add(ref)
                        continue
                    self.errors.append(f"{kind} atlas {key} missing file {ref}")

    def wire(self, file):
        trace = json.loads(file.read_text())
        self.actor_wire(trace, file.name)
        used = set(trace.get("terrain", {})) | set(trace.get("items", {}).values())
        for key in used & self.unconfirmed_native.keys():
            for ref in self.unconfirmed_native[key]:
                self.notices.append(f"Check native file {ref} used by {key}")
        for kind, known in (("geometry", self.geometry), ("culling", self.culling), ("terrain", self.atlas["terrain"])):
            for value, owners in trace[kind].items():
                if value in known or value.startswith("minecraft:"):
                    continue
                if kind == "terrain" and value in self.vanilla_terrain:
                    self.confirmed_terrain.add(value)
                elif kind == "terrain" and ":" not in value:
                    self.notices.append(f"Check vanilla Bedrock texture {value} on {owners[0]}")
                else:
                    self.errors.append(f"Missing {kind} {value} used by {owners[0]}")
        for item, icon in trace["items"].items():
            if (item.startswith("advancednetherite:") and item.endswith(("_helmet", "_chestplate", "_leggings", "_boots"))
                    or item in ("avaritia:infinity_helmet", "avaritia:infinity_chestplate", "avaritia:infinity_pants", "avaritia:infinity_boots")):
                if item not in self.attachables:
                    self.errors.append(f"Expected player armour attachable for {item}")
            if icon and icon not in self.atlas["item"] and not icon.startswith("minecraft:"):
                self.errors.append(f"Missing icon {icon} used by {item}")
        for event, target in trace.get("sounds", {}).items():
            if target == event and target not in self.sound_events:
                self.notices.append(f"No sound asset supplied for registered event {event}")
        for item, block in trace["placement"].items():
            if block not in trace["blocks"] and not block.startswith("minecraft:"):
                self.errors.append(f"Missing placeable block {block} used by {item}")
        return {k: len(v) if isinstance(v, (list, dict)) else v for k, v in trace.items()}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("storage", type=Path, help="config/hydraulic/storage")
    parser.add_argument("--wire", type=Path, nargs="+", default=[], help="Output from optional integration checks")
    parser.add_argument("--json", type=Path, help="Write a detailed report")
    args = parser.parse_args()
    audit = Audit()
    packs = sorted(args.storage.glob("*/*.mcpack"))
    if not packs:
        parser.error("No Hydraulic packs found under the storage directory")
    for path in packs:
        try:
            audit.pack(path)
        except (BadZipFile, ValueError, KeyError, TypeError, OSError, struct.error) as error:
            audit.errors.append(f"{path.name} failed · {error}")
    audit.textures()
    audit.check_actors()
    clients = {file.name: audit.wire(file) for file in args.wire}
    errors, notices = sorted(set(audit.errors)), sorted(set(audit.notices))
    report = dict(packs=audit.summary, clients=clients, errors=errors, notices=notices,
                  actors=sorted(audit.actors), actor_clips=sorted(audit.actor_clips), unavailable_actors=audit.unavailable_actors,
                  native_files=sorted(audit.confirmed_native),
                  native_reference_blobs=[audit.native_reference.get(name) for name in ("terrain_blob", "item_blob")],
                  vanilla_terrain=sorted(audit.confirmed_terrain), reference_blob=audit.reference.get("git_blob"))
    if args.json:
        args.json.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n")
    print(f"{len(packs)} packs, {len(audit.geometry)} geometries, {len(audit.attachables)} attachables, {len(clients)} wire captures, "
          f"{len(audit.actors)} actors, {len(audit.actor_clips)} loops, {len(audit.confirmed_terrain)} vanilla texture keys verified, {len(errors)} errors, {len(notices)} advisories")
    for problem in errors[:24] + notices[:8]:
        print(problem)
    return int(bool(errors))


if __name__ == "__main__":
    raise SystemExit(main())
