import { createSignal, onSettled } from "solid-js";
import type { WebCore } from "../generated/metronome_core.js";
import { Playback } from "./audio";
import type { AppEvent, Request, Settings, ViewModel } from "./protocol";

const STORAGE_KEY = "metronome.settings";

const readSettings = (defaults: Settings): Settings => {
  try {
    const entry = localStorage.getItem(STORAGE_KEY);
    const saved: unknown = entry === null ? null : JSON.parse(entry);
    const isUnsigned = (value: unknown): value is number =>
      typeof value === "number" && Number.isInteger(value) && value >= 0 && value <= 0xffff_ffff;
    if (saved && typeof saved === "object"
        && "bpm" in saved && isUnsigned(saved.bpm)
        && "beats" in saved && isUnsigned(saved.beats)
        && "subdivision" in saved && isUnsigned(saved.subdivision)
        && "accent" in saved && typeof saved.accent === "boolean") {
      return { bpm: saved.bpm, beats: saved.beats, subdivision: saved.subdivision, accent: saved.accent };
    }
  } catch {
    // The client still works if storage is unavailable or the entry is invalid.
  }
  return defaults;
};

// Create under the owning component so disposing it releases the browser and WASM resources.
export const createMetronome = (core: WebCore) => {
  const readView = (): ViewModel => JSON.parse(core.view());
  let currentView = readView();
  const [view, setView] = createSignal(currentView);
  const [status, setStatus] = createSignal("");

  const dispatch = (event: AppEvent) => {
    handleRequests(core.update(JSON.stringify(event)));
  };

  const handleRequests = (requests: string) => {
    const decoded: Request[] = JSON.parse(requests);
    for (const { id, effect } of decoded) {
      if ("Render" in effect) {
        currentView = readView();
        setView(currentView);
      } else if ("LoadSettings" in effect) {
        const settings = readSettings(effect.LoadSettings.defaults);
        handleRequests(core.resolve(id, JSON.stringify(settings)));
      } else if ("SaveSettings" in effect) {
        try {
          localStorage.setItem(STORAGE_KEY, JSON.stringify(effect.SaveSettings.settings));
        } catch {
          // Storage can be disabled or full.
        }
      } else if ("Playback" in effect) {
        const operation = effect.Playback;
        if (operation === "Stop") {
          playback.stop();
        } else if ("Start" in operation) {
          // Start synchronously from the Play gesture so Web Audio can resume.
          void playback.start(operation.Start);
        } else if ("Configure" in operation) {
          playback.configure(operation.Configure);
        }
      }
    }
  };

  const playback = new Playback(
    index => dispatch({ Beat: { index } }),
    message => {
      dispatch("PlaybackInterrupted");
      setStatus(message);
    },
  );
  dispatch("Initialize");

  const stop = () => {
    if (currentView.playing) dispatch("Stop");
  };
  onSettled(() => {
    const onVisibilityChange = () => {
      if (document.hidden) stop();
    };
    document.addEventListener("visibilitychange", onVisibilityChange);
    window.addEventListener("pagehide", stop);
    return () => {
      document.removeEventListener("visibilitychange", onVisibilityChange);
      window.removeEventListener("pagehide", stop);
      playback.stop();
      core.free();
    };
  });

  return {
    view,
    // A handler can dispatch twice in one turn (e.g. blur the tempo input,
    // then scale its value). Read the latest core snapshot without flushing Solid.
    latestView: () => currentView,
    status,
    dispatch,
    togglePlayback: () => {
      setStatus("");
      dispatch("TogglePlayback");
    },
  };
};
