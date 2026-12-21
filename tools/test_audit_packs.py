#!/usr/bin/env python3
"""Small generated descriptions for checking failure reporting without a server."""
from hashlib import md5
import unittest
from uuid import UUID

from audit_packs import Audit


class ActorAuditTests(unittest.TestCase):
    def setUp(self):
        self.audit = a = Audit()
        self.java = "example:beetle"
        self.token = UUID(bytes=md5(self.java.encode(), usedforsecurity=False).digest(), version=3).hex
        self.entity = "hydraulic:actor_" + self.token
        tag = self.entity.replace(":", ".")
        texture = "textures/entity/hydraulic/actor_" + self.token
        geometry = "geometry." + tag
        controller = "controller.render." + tag
        clip = "animation." + tag + ".idle"
        a.actors[self.entity] = {"identifier": self.entity, "textures": {"default": texture},
                                 "geometry": {"default": geometry}, "render_controllers": [controller],
                                 "materials": {"default": "entity_alphatest"},
                                 "animations": {"idle": clip}, "scripts": {"animate": [{"idle": "(1.0)"}]}}
        self.bone = {"name": "root", "cubes": [{"origin": [0, 0, 0], "size": [1, 1, 1], "uv": [0, 0]}]}
        a.actor_models[geometry] = {"description": {"texture_width": 8, "texture_height": 8}, "bones": [self.bone]}
        a.actor_render[controller] = {"geometry": "Geometry.default", "textures": ["Texture.default"],
                                      "materials": [{"*": "Material.default"}]}
        a.actor_skins[texture + ".png"] = (16, 16)
        a.actor_clips[clip] = {"loop": True, "bones": {"root": {"rotation": [0, 1, 0]}}}
        self.trace = {"actorRegistryCaptured": True, "registeredActors": [self.entity],
                      "spawnedActors": {self.java: self.entity}, "unavailableActors": {}}

    def test_complete(self):
        self.audit.check_actors()
        self.audit.actor_wire(self.trace, "test")
        self.assertEqual([], self.audit.errors)

    def test_missing_clip(self):
        self.audit.actor_clips.clear()
        self.audit.check_actors()
        self.assertIn("idle", self.audit.errors[0])

    def test_circular_model(self):
        self.bone["parent"] = "root"
        self.audit.check_actors()
        self.assertIn("bone hierarchy", self.audit.errors[0])

    def test_wrong_skin(self):
        key = next(iter(self.audit.actor_skins))
        self.audit.actor_skins[key] = (16, 32)
        self.audit.check_actors()
        self.assertIn("aspect ratio", self.audit.errors[0])

    def test_missing_registration(self):
        self.trace["registeredActors"].clear()
        self.audit.actor_wire(self.trace, "test")
        self.assertTrue(any("registry and packs" in error for error in self.audit.errors))

    def test_spawn_for_other_actor(self):
        self.trace["spawnedActors"] = {"example:another": self.entity}
        self.audit.actor_wire(self.trace, "test")
        self.assertIn("inconsistent spawn", self.audit.errors[0])

    def test_conflicting_spawn_result(self):
        self.trace["unavailableActors"][self.java] = "example failure"
        self.audit.actor_wire(self.trace, "test")
        self.assertIn("inconsistent spawn", self.audit.errors[0])


if __name__ == "__main__":
    unittest.main()
