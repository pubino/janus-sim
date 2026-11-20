/**
 * @template {Element} T
 * @param {string} id
 * @param {{new(): T}} constructor
 */
function find(id, constructor) {
  const node = document.getElementById(id);
  if (!(node instanceof constructor)) throw new Error(`Missing element ${id}`);
  return node;
}

const preset = find("preset", HTMLSelectElement);
const dt = find("dt", HTMLInputElement);
const warp = find("warp", HTMLInputElement);
const bodies = find("count", HTMLInputElement);
const method = find("method", HTMLSelectElement);
const stepMode = find("step-mode", HTMLSelectElement);
const center = find("center", HTMLSelectElement);
const canvas = find("plot", HTMLCanvasElement);
const zoom = find("zoom", HTMLInputElement);
const showTrails = find("trails", HTMLInputElement);
const original = find("original", HTMLInputElement);
const iteration = find("step-number", HTMLElement);
const time = find("time", HTMLElement);
const date = find("date", HTMLElement);
const energy = find("energy", HTMLElement);
const monthDay = new Intl.DateTimeFormat(undefined, { month: "short", day: "numeric", timeZone: "UTC" });
/** @type {Map<string, import("./protocol").PresetMetadata>} */
const presets = new Map();
/** @type {import("./protocol").Reference | null} */
let active = null;
/** @type {number[][][]} */
let trails = [];
let previousStep = -1;
let fixedStep = "";
let variableStep = "";
let selectedCenter = -1;

/** @param {import("./protocol").PresetMetadata[]} catalog */
export function loadPresets(catalog) {
  for (const item of catalog) {
    presets.set(item.name, item);
    preset.add(new Option(item.name, item.name));
  }
  preset.value = "ephemeris Epimetheus/Janus";
  selectPreset();
}

export function selectPreset() {
  const item = presets.get(preset.value);
  if (!item) throw new Error("Unknown instance.");
  fixedStep = String(item.dt);
  variableStep = "0.01";
  stepMode.value = "fixed";
  dt.value = fixedStep;
  warp.value = String(item.warp);
  bodies.value = String(item.count);
  bodies.disabled = !["Saturn/Janus", "Saturn/Janus/L5"].includes(item.name);
  selectedCenter = item.center;
  zoom.value = "0";
}

dt.addEventListener("change", () => {
  if (stepMode.value === "fixed") fixedStep = dt.value;
  else variableStep = dt.value;
});
stepMode.addEventListener("change", () => {
  dt.value = stepMode.value === "fixed" ? fixedStep : variableStep;
});

for (const control of [center, zoom, original, showTrails]) {
  const event = control === zoom ? "input" : "change";
  control.addEventListener(event, () => {
    if (control === center) selectedCenter = Number(center.value);
    trails = [];
    previousStep = -1;
  });
}

export function stepsPerFrame() {
  return warp.valueAsNumber;
}

export function getTiming() {
  return { dt: dt.valueAsNumber, adaptive: stepMode.value === "variable" };
}

export function getParameters() {
  return { preset: preset.value, ...getTiming(), count: bodies.valueAsNumber, method: method.value };
}

/** @param {number} years */
function formatDate(years) {
  const year = Math.floor(years);
  const day = Math.min(364, Math.floor(365 * (years - year)));
  const stamp = new Date(Date.UTC(2001, 0, day + 1)); // The original date table uses 365 days.
  return `${monthDay.format(stamp)}, ${year}`;
}

/** @param {import("./protocol").Frame} frame @param {import("./protocol").Reference | null} reference */
export function render(frame, reference) {
  if (!reference) return;
  const item = presets.get(preset.value);
  if (!item) return;
  const [step, elapsed, diagnostic, positions] = frame;
  const [radii, colors, names, initialAngle, initialVelocities] = reference;
  iteration.textContent = step.toLocaleString();
  time.textContent = elapsed === 0 ? "0" : elapsed.toPrecision(6);
  date.textContent = formatDate(item.date + elapsed / 1.0029);
  energy.textContent = typeof diagnostic === "number" ? (1e12 * diagnostic).toPrecision(6) : "—";

  if (active !== reference) {
    active = reference;
    center.replaceChildren(new Option("Origin", "-1"),
      ...names.map((name, index) => new Option(name, String(index))));
    selectedCenter = Math.min(selectedCenter, names.length - 1);
    center.value = String(selectedCenter);
    trails = [];
    previousStep = -1;
  }
  const index = selectedCenter;
  const inVelocitySpace = original.checked;
  const points = inVelocitySpace ? initialVelocities : positions;
  const angle = inVelocitySpace ? initialAngle : (
    step > 0 && index > 0
      ? Math.atan2(positions[index][1] - positions[0][1], positions[index][0] - positions[0][0])
      : 0
  );
  const c = Math.cos(angle), s = Math.sin(angle);
  const [originX, originY] = index < 0 ? [0, 0] : points[index];
  const projected = points.map(([x, y]) => {
    const dx = x - originX, dy = y - originY;
    return [c * dx + s * dy, -s * dx + c * dy];
  });

  const painter = canvas.getContext("2d");
  if (!painter) throw new Error("Canvas rendering is unavailable.");
  const { width, height } = canvas;
  const scale = width / (2 * item.zoom) * (2 ** zoom.valueAsNumber);
  painter.fillStyle = "#f5f8fb";
  painter.fillRect(0, 0, width, height);
  painter.strokeStyle = "#e0e8ef";
  painter.lineWidth = 1;
  painter.beginPath();
  painter.moveTo(width / 2, 0);
  painter.lineTo(width / 2, height);
  painter.moveTo(0, height / 2);
  painter.lineTo(width, height / 2);
  painter.stroke();

  if (showTrails.checked && !inVelocitySpace && step !== previousStep) {
    if (trails.length === 100) trails.shift();
    trails.push(projected);
    previousStep = step;
  }
  if (showTrails.checked && !inVelocitySpace) {
    painter.fillStyle = "#8094aa";
    for (const snapshot of trails) {
      for (const [x, y] of snapshot) {
        painter.fillRect(width / 2 + x * scale, height / 2 - y * scale, 1.5, 1.5);
      }
    }
  }
  for (let i = projected.length - 1; i >= 0; i--) {
    const [x, y] = projected[i];
    const marker = inVelocitySpace ? 3.6 : Math.max(3.6, radii[i] * scale);
    painter.beginPath();
    painter.arc(width / 2 + x * scale, height / 2 - y * scale, marker, 0, 2 * Math.PI);
    painter.fillStyle = `#${colors[i].toString(16).padStart(6, "0")}`;
    painter.fill();
    painter.strokeStyle = "#334f68";
    painter.stroke();
  }
}
