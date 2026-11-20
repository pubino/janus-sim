export type Vector = number[];
export type Frame = [step: number, time: number, energy: number | null | undefined, positions: Vector[]];
export type Reference = [radii: number[], colors: number[], names: string[], initialAngle: number, initialVelocities: Vector[]];
export interface PresetMetadata { name: string; dt: number; date: number; center: number; zoom: number; warp: number; count: number }
export type PresetData = Omit<PresetMetadata, "count"> & { bodies: (number | string)[][] };
export type Timing = { dt: number; adaptive: boolean };
export type Parameters = Timing & { preset: string; count: number; method: string };
export type Request =
  | { type: "reset"; id: number; parameters: Parameters }
  | ({ type: "advance"; id: number; steps: number } & Timing);
export type Reply =
  | { type: "ready"; presets: PresetMetadata[] }
  | { type: "fatal" }
  | { type: "reset"; id: number; frame: Frame; reference: Reference }
  | { type: "advance"; id: number; frame: Frame }
  | { type: "failed"; id: number; message: string };
export interface Proxy<T> {
  toJs(options: { create_pyproxies: false }): T;
  destroy(): void;
}
export interface SimulationProxy {
  set_timing(dt: number, adaptive: boolean): void;
  advance(steps: number): void;
  frame(): Proxy<Frame>;
  reference(): Proxy<Reference>;
  destroy(): void;
}
export interface WorkerScope {
  importScripts(url: string): void;
  location: Location;
  loadPyodide(options: { indexURL: string }): Promise<{
    FS: { writeFile(path: string, contents: string): void };
    loadPackage(name: "numpy"): Promise<void>;
    runPython(code: string): (parameters: string, data: string) => SimulationProxy;
  }>;
  onmessage: (event: MessageEvent<Request>) => void;
  postMessage(message: Reply): void;
}
