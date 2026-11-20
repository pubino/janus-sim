# Janus-Epimetheus Simulator

[Run in your browser](https://pubino.github.io/janus-sim/).

The browser includes all 22 original presets and both integrators. Leapfrog
preserves the radius-based force floor and the source-specific J2 term after
the initial force evaluation. Hermite preserves the Java predictor–corrector
and jerk update. Variable stepping scales the minimum pairwise L1
distance-to-speed ratio. Presets that trigger the periodic velocity kicks
use the original schedule. The build uses a fixed seed so the original
draws and reset behavior are reproducible.

The two Saturn/Janus particle presets support changing the body count. The
grouped variant accepts counts the Java initializer fills completely.
The other presets use their published Java body counts.

The Python model runs in a Pyodide worker. The container suite checks the
port against the original Java app and exercises the browser controls.

### Browser development

```sh
docker-compose up --build preview
# Open http://localhost:8000
docker-compose run --build --rm js-check
docker-compose run --build --rm test
```

For a local test with JDK 25, uv and Node installed:

```sh
uv sync --locked --python 3.13.12
uv run python scripts/build_site.py
uv run playwright install --only-shell chromium
uv run python -m unittest discover -s tests -v
npm ci
npm run check
```

Part of [Prof. Robert Vanderbei's Java Applications](https://pubino.github.io/vanderbei-apps#janus-sim).

A Java-based N-body gravitational simulator by Professor Robert Vanderbei, Princeton University, for Saturn's co-orbital moons Janus and Epimetheus. This simulation demonstrates the unique "horseshoe orbit" dynamics where these two moons periodically swap orbital positions.

## Overview

This simulation models:
- Saturn and its gravitational field (including J2 oblateness)
- Janus and Epimetheus in their co-orbital configuration
- Various scenarios: Solar System, Saturn's moons, binary stars, and more
- Real ephemeris data for accurate initial conditions
- Multiple numerical integrators (Midpoint/Leapfrog, Hermite)

## Running the Application

### Prerequisites

- Java 11 or later (tested with Java 25)

### Quick Start

From the `janus-sim` directory:

```bash
# Build and run
make run

# Or build the macOS app and double-click it
make app
open dist/JanusSimulator.app
```

### Usage

1. Select a scenario from the **Instance** dropdown:
   - **ephemeris Epimetheus/Janus**: Real orbital data
   - **ideal Epimetheus/Janus**: Simplified model
   - **Saturn's Inner Moons**: Multiple moons
   - **Solar System**: Full planetary system
   - **Jupiter/Saturn resonance**: Orbital resonance demo
   - And many more...

2. Adjust parameters:
   - **dt**: Time step for numerical integration
   - **warp**: Speed multiplier (steps per display update)
   - **n**: Number of bodies
   - **center on**: Body index to center the view

3. Click **Start** to begin the animation
4. Use **Pause/Play** to control the simulation
5. Use **+/-** buttons to zoom in/out
6. Toggle **Show/Hide Trails** to see orbital paths

### Numerical Integrators

- **Midpoint (Leapfrog)**: Symplectic integrator (default)
- **Hermite**: Higher-order predictor-corrector method

## Development

### Project Structure

```
janus-sim/
├── astro/galaxy/
│   ├── Janus.java           # Main application (JApplet-based GUI)
│   ├── JanusCanvas.java     # Animation canvas and physics engine
│   ├── Body3d.java          # 3D celestial body class
│   └── Data3d.java          # Initial conditions and ephemeris data
├── myutil/
│   ├── AppletFrame.java     # Frame wrapper for running applets standalone
│   ├── GL.java              # Graphics library for 2D drawing
│   ├── SL.java              # String/number parsing utilities
│   └── Format.java          # Number formatting utilities
├── scripts/
│   ├── build.sh             # Build JAR file
│   ├── create-app-bundle.sh # Create macOS .app bundle
│   ├── setup-notarization.sh# Setup Apple credentials
│   └── sign-and-notarize.sh # Sign and notarize for distribution
├── Makefile                 # Build automation
├── README.md
└── .gitignore
```

### Building with Make

```bash
make           # Build JAR file
make app       # Build macOS app bundle
make run       # Build and run
make clean     # Clean build artifacts
make distclean # Clean everything
```

## Scientific Background

### Janus and Epimetheus

Janus and Epimetheus are unique moons of Saturn that share nearly the same orbit. Every ~4 years, the inner moon catches up to the outer moon, and gravitational interaction causes them to swap places - the inner moon moves outward and the outer moon moves inward. This creates a "horseshoe orbit" pattern when viewed in a rotating reference frame.

### Physics Features

- **J2 Oblateness**: Saturn's equatorial bulge affects orbital dynamics
- **Variable time stepping**: Adaptive step size for close encounters
- **Energy conservation monitoring**: Track simulation accuracy
- **Multiple integrators**: Compare numerical methods

## History

This simulator was originally written as a Java Applet for web browsers. It has been updated to run as a standalone desktop application.
