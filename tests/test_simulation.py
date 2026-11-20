import json
import subprocess
import tempfile
import unittest
from pathlib import Path
from typing import Any, ClassVar

import numpy as np

from web.simulation import create

ROOT = Path(__file__).resolve().parents[1]
METHODS = {
    "leapfrog": "Midpoint (Leapfrog)",
    "hermite": "Hermite",
}


class JanusTest(unittest.TestCase):
    directory: ClassVar[str]
    presets: ClassVar[dict[str, Any]]

    @classmethod
    def setUpClass(cls) -> None:
        directory = tempfile.TemporaryDirectory()
        cls.addClassCleanup(directory.cleanup)
        cls.directory = directory.name
        subprocess.run(
            [
                "javac",
                "--release",
                "25",
                "-d",
                cls.directory,
                *sorted((ROOT / "astro/galaxy").glob("*.java")),
                *sorted((ROOT / "myutil").glob("*.java")),
                ROOT / "scripts/OrbitReference.java",
            ],
            check=True,
            timeout=60,
        )
        cls.presets = {data["name"]: data for data in cls.java("catalog")}

    @classmethod
    def java(cls, *args: str) -> list[Any]:
        output = subprocess.check_output(
            [
                "java",
                "--add-opens",
                "java.base/java.lang=ALL-UNNAMED",
                "--add-opens",
                "java.base/java.util=ALL-UNNAMED",
                "-Djava.awt.headless=true",
                "-cp",
                cls.directory,
                "astro.galaxy.OrbitReference",
                *args,
            ],
            text=True,
            timeout=45,
        )
        result = json.loads(output.splitlines()[-1])
        assert isinstance(result, list)
        return result

    def compare(
        self,
        name: str,
        method: str,
        count: int | None = None,
        variable: bool = False,
        checkpoints: tuple[int, ...] = (0, 1, 16),
    ) -> None:
        preset = self.presets[name]
        model = create(
            json.dumps(
                {
                    "count": len(preset["bodies"]) if count is None else count,
                    "method": method,
                    "dt": preset["dt"],
                    "adaptive": variable,
                }
            ),
            json.dumps(preset),
        )
        before = 0
        for step, elapsed, angle, rows, derivatives in self.java(
            "trace",
            name,
            METHODS[method],
            "" if count is None else str(count),
            str(variable).lower(),
            *(str(step) for step in checkpoints),
        ):
            for start in range(before, step, 5000):
                model.advance(min(5000, step - start))
            actual = np.column_stack((model.positions, model.velocities))
            expected = np.asarray([row[6:] for row in rows])
            self.assertTrue(np.isfinite(actual).all())
            self.assertTrue(np.isfinite(expected).all())
            np.testing.assert_allclose(actual, expected, rtol=2e-8, atol=9e-11)
            np.testing.assert_allclose(
                np.column_stack((model.acceleration, model.jerk)),
                derivatives,
                rtol=6e-7,
                atol=4e-8,
            )
            np.testing.assert_allclose(
                model.masses, [row[0] for row in rows], rtol=2e-14
            )
            np.testing.assert_array_equal(model.colors, [row[4] for row in rows])
            self.assertAlmostEqual(model.time, elapsed, delta=2e-12)
            x, y, _ = model.positions[preset["center"]] - model.positions[0]
            actual_angle = np.arctan2(y, x) if step > 0 and preset["center"] > 0 else 0
            self.assertAlmostEqual(actual_angle, angle, delta=3e-9)
            before = step

    def test_all_22_original_presets_and_leapfrog(self) -> None:
        self.assertEqual(len(self.presets), 22)
        deployed = json.loads((ROOT / "build/site/presets.json").read_text())
        self.assertEqual(deployed, list(self.presets.values()))
        for name in self.presets:
            with self.subTest(preset=name):
                self.compare(name, "leapfrog")

    def test_hermite_and_variable_stepping(self) -> None:
        self.compare("ephemeris Epimetheus/Janus", "hermite")
        for method in METHODS:
            with self.subTest(method=method):
                self.compare("ephemeris Epimetheus/Janus", method, variable=True)

    def test_generated_particle_counts_match_java(self) -> None:
        self.compare("Saturn/Janus", "leapfrog", count=34)
        self.compare("Saturn/Janus/L5", "hermite", count=25)

    def test_both_periodic_velocity_perturbations_match_java(self) -> None:
        for name in ("ideal Epimetheus/Janus", "Epimetheus/Janus separated"):
            with self.subTest(preset=name):
                self.compare(name, "leapfrog", checkpoints=(9999, 10000, 10016))

    def test_rejects_an_uninitialized_saturn_particle_count(self) -> None:
        preset = self.presets["Saturn/Janus"]
        with self.assertRaisesRegex(ValueError, "16–18"):
            create(
                json.dumps(
                    {"count": 35, "method": "leapfrog", "dt": 0.01, "adaptive": False}
                ),
                json.dumps(preset),
            )
