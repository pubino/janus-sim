"""The Janus desktop app's three-dimensional gravitational integrators."""

import json
from math import cos, isfinite, pi, sin, sqrt
from typing import TypedDict, cast

import numpy as np
from numpy.typing import NDArray

G = 1.183804e-4
MAX_BODIES = 512
VARIABLE_COUNTS = ("Saturn/Janus", "Saturn/Janus/L5")
Array = NDArray[np.float64]
Body = tuple[
    float, float, float, float, int, str, float, float, float, float, float, float
]


class Preset(TypedDict):
    name: str
    dt: float
    warp: int
    date: float
    center: int
    zoom: float
    randomWalk: int
    seedState: int
    bodies: list[Body]


class JavaRandom:
    def __init__(self, state: int) -> None:
        self.state = state

    def bits(self, width: int) -> int:
        self.state = (self.state * 0x5DEECE66D + 11) & ((1 << 48) - 1)
        return self.state >> (48 - width)

    def random(self) -> float:
        return ((self.bits(26) << 27) + self.bits(27)) / (1 << 53)


def channel(value: float) -> int:
    return int(np.float32(value) * np.float32(255) + np.float32(0.5))


def initial_conditions(preset: Preset, count: int) -> list[Body]:
    bodies = preset["bodies"]
    if count == len(bodies):
        return bodies
    name = preset["name"]
    if name not in VARIABLE_COUNTS:
        raise ValueError("This preset uses its original fixed number of bodies.")
    grouped = name == "Saturn/Janus"
    if grouped and count != 2 and (count < 16 or count % 16 > 2):
        raise ValueError("Use 2 bodies or a count in groups such as 16–18 or 32–34.")

    rng = JavaRandom(524 ^ 0x5DEECE66D)
    result = bodies[:2]
    radius = 0.00101251
    angle = pi / 3
    speed = sqrt(G * bodies[0][0] / radius)
    for index in range(2, count):
        group, ray = divmod(index - 2, 16)
        phase = (2 * pi * ray) / 16
        extra = 0.001 * speed * (group + 1) * 16 / count if grouped else 0.0
        blue = group * 16.0 / count
        peak = max(blue, 1 - blue)
        color = (channel((1 - blue) / peak) << 16) | channel(blue / peak)
        result.append(
            (
                0,
                bodies[0][1] / (400000 if grouped else 4000),
                0,
                0,
                color if grouped else 0xFFFFFF,
                "",
                radius * cos(angle),
                radius * sin(angle),
                0.000001 * (rng.random() - 0.5) * radius,
                -speed * sin(angle) - extra * sin(angle + phase) + bodies[0][9],
                speed * cos(angle) + extra * cos(angle + phase) + bodies[0][10],
                0,
            )
        )
    return result


def squared(vectors: Array) -> Array:
    x, y, z = np.moveaxis(vectors, -1, 0)
    return cast(Array, x * x + y * y + z * z)


class Simulation:
    def __init__(
        self, preset: Preset, count: int, method: str, dt: float, adaptive: bool
    ) -> None:
        rows = initial_conditions(preset, count)
        self.positions: Array = np.asarray([row[6:9] for row in rows])
        self.velocities: Array = np.asarray([row[9:12] for row in rows])
        self.masses: Array = np.asarray([row[0] for row in rows])
        self.radii = [row[1] for row in rows]
        self.colors = [row[4] for row in rows]
        self.names = [row[5] or f"Body {i}" for i, row in enumerate(rows)]
        if not rows[0][5] and rows[0][0] == 95.2:
            self.names[0] = "Saturn"
        if preset["name"] in VARIABLE_COUNTS:
            self.names[1] = "Janus"

        self.sources = int(np.flatnonzero(self.masses)[-1]) + 1
        softening = np.asarray([row[2] for row in rows])
        floor = softening[:, None] + softening[None, : self.sources]
        self.floor_squared = floor * floor
        self.floor_cubed = self.floor_squared * floor
        self.strength = G * self.masses[: self.sources]
        radii = np.asarray(self.radii[: self.sources])
        j2 = np.asarray([row[3] for row in rows[: self.sources]])
        self.oblateness = 1.5 * G * self.masses[: self.sources] * j2 * radii * radii
        self.has_oblateness = bool(np.any(j2))
        self.pairs = np.triu_indices(len(rows), k=1)
        self.energy_pairs = np.triu_indices(self.sources, k=1)
        self.rng = JavaRandom(preset["seedState"])
        self.random_walk = preset["randomWalk"]
        self.original_speed = sqrt(
            self.velocities[1, 0] ** 2 + self.velocities[1, 1] ** 2
        )
        first = self.positions[1]
        self.initial_angle = float(np.arctan2(first[1], first[0]))
        self.initial_velocities = self.velocities.copy()
        self.method = method
        self.dt, self.adaptive = dt, adaptive
        self.steps = 0
        self.time = 0.0
        self.acceleration, self.jerk = self.force(
            self.positions, self.velocities, initial=True
        )

    def force(
        self, positions: Array, velocities: Array, *, initial: bool = False
    ) -> tuple[Array, Array]:
        delta = positions[None, : self.sources, :] - positions[:, None, :]
        r2 = squared(delta)
        np.fill_diagonal(r2, np.inf)
        if self.method == "hermite":
            effective = np.maximum(r2, self.floor_squared)
            if np.any(effective == 0):
                raise ValueError("Two bodies reached zero separation.")
            cube = effective * np.sqrt(effective)
            relative = velocities[None, : self.sources, :] - velocities[:, None, :]
            rate = np.sum(delta * relative, axis=2) / effective
            if not initial:
                rate *= r2 < self.floor_squared
            derivative = relative - (3 * rate)[..., None] * delta
            jerk = np.cumsum(
                self.strength[None, :, None] * derivative / cube[..., None], axis=1
            )[:, -1, :]
        else:
            r = np.sqrt(r2)
            cube = np.maximum(r * r * r, self.floor_cubed)
            if np.any(cube == 0):
                raise ValueError("Two bodies reached zero separation.")
            jerk = np.zeros_like(positions)

        gravity = self.strength[None, :, None] * delta / cube[..., None]
        if self.method == "leapfrog" and not initial and self.has_oblateness:
            # The Java refresh includes J2 after each source's gravity term.
            active = self.oblateness != 0
            r = np.sqrt(r2[:, active])
            fifth = cube[:, active] * r * r
            if np.any(fifth == 0):
                raise ValueError("A body reached the center of an oblate source.")
            correction = np.zeros_like(gravity)
            correction[:, active] = (
                -self.oblateness[None, active, None]
                * delta[:, active]
                / fifth[..., None]
            )
            gravity = np.stack((gravity, correction), axis=2).reshape(
                len(positions), -1, 3
            )
        return np.cumsum(gravity, axis=1)[:, -1, :], jerk

    def step_size(self, x: Array, v: Array) -> float:
        if not self.adaptive:
            return self.dt
        left, right = self.pairs
        distance = np.sum(np.abs(x[left] - x[right]), axis=1)
        speed = np.sum(np.abs(v[left] - v[right]), axis=1)
        return self.dt * float(np.min(distance / (speed + 1e-30), initial=1e300))

    def perturb(self, velocities: Array) -> None:
        if self.random_walk == 5:
            velocities[0, 0] += 1e-3 * cos(pi / 4)
            velocities[0, 2] += 1e-3 * sin(pi / 4)
        elif self.random_walk == 1:
            magnitude = self.original_speed * 0.0000025
            for body in range(1, len(velocities)):
                theta = 2 * pi * self.rng.random()
                phi = 2 * pi * self.rng.random()
                velocities[body, 0] += magnitude * cos(theta) * cos(phi)
                velocities[body, 1] += magnitude * sin(theta) * cos(phi)
                velocities[body, 2] += magnitude * sin(phi)

    def hermite(
        self, x: Array, v: Array, dt: float
    ) -> tuple[Array, Array, Array, Array]:
        a0, j0 = self.acceleration, self.jerk
        predicted_x = x + (v * dt + a0 * dt * dt / 2 + j0 * dt * dt * dt / 6)
        predicted_v = v + (a0 * dt + j0 * dt * dt / 2)
        a1, j1 = self.force(predicted_x, predicted_v)
        velocity = v + (a0 + a1) * dt / 2 + (j0 - j1) * dt * dt / 12
        position = x + (v + velocity) * dt / 2 + (a0 - a1) * dt * dt / 12
        return position, velocity, a1, j1

    def advance(self, steps: int) -> None:
        if type(steps) is not int or not 1 <= steps <= 5000:
            raise ValueError("Use 1 to 5,000 steps per frame.")
        try:
            with np.errstate(over="raise", invalid="raise", divide="raise"):
                for _ in range(steps):
                    x, v = self.positions, self.velocities
                    if (self.steps + 1) % 10000 == 0 and self.random_walk:
                        v = v.copy()
                        self.perturb(v)
                    dt = self.step_size(x, v)
                    if self.method == "hermite":
                        x, v, a, j = self.hermite(x, v, dt)
                    else:
                        v = v + self.acceleration * dt / 2
                        x = x + v * dt
                        a, j = self.force(x, v)
                        v = v + a * dt / 2
                    if not np.isfinite(x).all() or not np.isfinite(v).all():
                        raise FloatingPointError("Non-finite position or velocity.")
                    self.positions, self.velocities = x, v
                    self.acceleration, self.jerk = a, j
                    self.time += dt
                    self.steps += 1
        except FloatingPointError as error:
            raise ValueError("The integrator exceeded its numerical range.") from error

    def energy(self) -> float | None:
        count = self.sources
        left, right = self.energy_pairs
        with np.errstate(divide="ignore", invalid="ignore", over="ignore"):
            distances = np.sqrt(squared(self.positions[left] - self.positions[right]))
            potential = -G * self.masses[left] * self.masses[right] / distances
            kinetic = self.masses[:count] * squared(self.velocities[:count])
            result = float(np.sum(kinetic) + 2 * np.sum(potential))
        return result if isfinite(result) else None

    def frame(self) -> tuple[int, float, float | None, list[list[float]]]:
        return (
            self.steps,
            self.time,
            self.energy(),
            cast(list[list[float]], self.positions.tolist()),
        )

    def reference(
        self,
    ) -> tuple[list[float], list[int], list[str], float, list[list[float]]]:
        return (
            self.radii,
            self.colors,
            self.names,
            self.initial_angle,
            cast(list[list[float]], self.initial_velocities.tolist()),
        )

    def set_timing(self, dt: float, adaptive: bool) -> None:
        if type(adaptive) is not bool:
            raise ValueError("Choose fixed or variable steps.")
        self.dt = time_step(dt)
        self.adaptive = adaptive


def time_step(value: object) -> float:
    if (
        isinstance(value, bool)
        or not isinstance(value, (float, int))
        or not 1e-8 <= value <= 1
    ):
        raise ValueError("Use a step or scale from 0.00000001 to 1.")
    return float(value)


def create(parameters: str, exported: str) -> Simulation:
    options = json.loads(parameters)
    if not isinstance(options, dict):
        raise ValueError("Choose an integrator and simulation parameters.")
    preset = cast(Preset, json.loads(exported))
    count, method, adaptive = (
        options.get("count"),
        options.get("method"),
        options.get("adaptive"),
    )
    if type(count) is not int or not 2 <= count <= MAX_BODIES:
        raise ValueError("Use 2 to 512 bodies.")
    if method not in ("leapfrog", "hermite") or type(adaptive) is not bool:
        raise ValueError("Choose a supported integrator and step mode.")
    return Simulation(preset, count, method, time_step(options.get("dt")), adaptive)
