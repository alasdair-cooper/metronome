import { createMemo, createSignal, For, onSettled } from "solid-js";
import { render } from "@solidjs/web";
import init, { WebCore } from "../generated/metronome_core.js";
import { Playback } from "./audio";
import type { AppEvent, Request, Rhythm, Settings, ViewModel } from "./protocol";
import "./style.css";

const MIN_BPM = 20;
const MAX_BPM = 300;
const BAR_LENGTHS = Array.from({ length: 12 }, (_, index) => index + 1);
const SYMBOLS = ["♩", "♫", "³♫", "♬"];
const SUBDIVISIONS = navigator.language.toLowerCase() === "en-gb"
  ? ["Crotchets", "Quavers", "Triplets", "Semiquavers"]
  : ["Quarter notes", "Eighth notes", "Triplets", "Sixteenth notes"];
const STORAGE_KEY = "metronome.settings";

function readSettings(defaults: Settings): Settings {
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
}

function TempoStep(props: { delta: number; label: string; disabled: boolean; onStep: () => void }) {
  let timer: number | undefined;
  let holding = false;
  let started = 0;
  let pointerId: number | undefined;
  const stop = () => {
    clearTimeout(timer);
    holding = false;
    pointerId = undefined;
  };
  const repeat = () => {
    if (!holding || props.disabled) return stop();
    props.onStep();
    timer = setTimeout(repeat, performance.now() - started >= 2_000 ? 45 : 90);
  };
  const start = () => {
    if (holding || props.disabled) return;
    holding = true;
    started = performance.now();
    props.onStep();
    timer = setTimeout(repeat, 400);
  };
  onSettled(() => {
    const onVisibilityChange = () => { if (document.hidden) stop(); };
    window.addEventListener("blur", stop);
    window.addEventListener("pagehide", stop);
    document.addEventListener("visibilitychange", onVisibilityChange);
    return () => {
      stop();
      window.removeEventListener("blur", stop);
      window.removeEventListener("pagehide", stop);
      document.removeEventListener("visibilitychange", onVisibilityChange);
    };
  });
  return (
    <button type="button" class={{ step: true, fine: Math.abs(props.delta) === 1 }}
            aria-label={props.label} disabled={props.disabled}
            onPointerDown={event => {
              if (!event.isPrimary || event.button !== 0 || holding) return;
              event.currentTarget.setPointerCapture(event.pointerId);
              start();
              pointerId = event.pointerId;
            }}
            onPointerMove={event => {
              if (event.pointerId !== pointerId) return;
              const bounds = event.currentTarget.getBoundingClientRect();
              if (event.clientX < bounds.left || event.clientX > bounds.right ||
                  event.clientY < bounds.top || event.clientY > bounds.bottom) stop();
            }}
            onPointerUp={event => { if (event.pointerId === pointerId) stop(); }}
            onPointerCancel={stop} onLostPointerCapture={stop} onBlur={stop}
            onKeyDown={event => {
              if (event.key === " " || event.key === "Enter") {
                event.preventDefault();
                if (!event.repeat) start();
              }
            }}
            onKeyUp={event => {
              if (event.key === " " || event.key === "Enter") {
                event.preventDefault();
                stop();
              }
            }}
            onClick={event => {
              // Pointer and keyboard presses are handled above; retain native
              // click activation for assistive technology without a double step.
              if (event.detail === 0 && !props.disabled) props.onStep();
            }}
            onContextMenu={event => event.preventDefault()}>
      {props.delta === -1 ? "−" : props.delta === 1 ? "+" : props.delta < 0 ? "−10" : "+10"}
    </button>
  );
}

function Metronome({ core }: { core: WebCore }) {
  const readView = (): ViewModel => JSON.parse(core.view());
  let currentView = readView();
  const presets = currentView.tempo_presets;
  const [view, setView] = createSignal(currentView);
  const [status, setStatus] = createSignal("");
  const beatNumbers = createMemo(() => BAR_LENGTHS.slice(0, view().beats));
  const beatCount = () => `${view().beats} ${view().beats === 1 ? "beat" : "beats"}`;
  let tempoInput!: HTMLInputElement;
  let rhythmDialog!: HTMLDialogElement;

  function dispatch(event: AppEvent) {
    handleRequests(core.update(JSON.stringify(event)));
  }

  function handleRequests(requests: string) {
    const decoded: Request[] = JSON.parse(requests);
    for (const { id, effect } of decoded) {
      if ("Render" in effect) {
        // Event handlers need the latest view even before Solid commits the DOM update.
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
          // Invoke start in the Play click handler so Web Audio can use the user gesture.
          void playback.start(operation.Start);
        } else if ("Configure" in operation) {
          playback.configure(operation.Configure);
        }
      }
    }
  }

  function stop() {
    if (currentView.playing) dispatch("Stop");
  }

  const playback = new Playback(
    index => dispatch({ Beat: { index } }),
    message => {
      dispatch("PlaybackInterrupted");
      setStatus(message);
    },
  );
  dispatch("Initialize");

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

  function setTempo(bpm: number) {
    dispatch({ SetTempo: { bpm: Math.max(MIN_BPM, Math.min(MAX_BPM, bpm)) } });
  }

  function adjustTempo(delta: number) {
    tempoInput.blur();
    dispatch({ AdjustTempo: { delta } });
  }

  function scaleTempo(factor: number) {
    tempoInput.blur();
    setTempo(Math.round(currentView.bpm * factor));
  }

  function commitTempo(event: FocusEvent & { currentTarget: HTMLInputElement }) {
    const bpm = event.currentTarget.valueAsNumber;
    if (Number.isInteger(bpm) && bpm !== currentView.bpm) setTempo(bpm);
    event.currentTarget.value = String(currentView.bpm);
  }

  function selectPreset(event: Event & { currentTarget: HTMLSelectElement }) {
    const bpm = Number(event.currentTarget.value);
    tempoInput.blur();
    setTempo(bpm);
    event.currentTarget.selectedIndex = 0;
  }

  function togglePlayback() {
    tempoInput.blur();
    setStatus("");
    dispatch("TogglePlayback");
  }

  function configure(change: Partial<Rhythm>) {
    const { beats, subdivision, accent } = currentView;
    dispatch({ Configure: { beats, subdivision, accent, ...change } });
  }

  return (
    <main>
      <h1>Metronome</h1>
      <div>
        <div class="marking">
          <span class="marking-label" aria-hidden="true">{view().marking}</span>
          <span class="marking-arrow" aria-hidden="true">▾</span>
          <select aria-label="Tempo preset" onChange={selectPreset}>
            <option value="" disabled selected>{view().marking}</option>
            {presets.map(({ name, bpm }) => <option value={bpm}>{name} · {bpm} BPM</option>)}
          </select>
        </div>
        <div class="tempo">
          <input id="tempo" ref={tempoInput} type="number" inputmode="numeric"
                 min={MIN_BPM} max={MAX_BPM} value={view().bpm} aria-label="Tempo in beats per minute"
                 onFocus={event => event.currentTarget.select()} onBlur={commitTempo}
                 onKeyDown={event => {
                   if (event.key === "Escape") event.currentTarget.value = String(currentView.bpm);
                   if (event.key === "Escape" || event.key === "Enter") event.currentTarget.blur();
                 }} />
        </div>
        <p class="caption"><span aria-hidden="true">♩ &nbsp;</span>beats per minute</p>
        <div class="tempo-rail" role="group" aria-label="Adjust tempo" aria-describedby="hold-hint">
          {[-10, -1, 1, 10].map(delta =>
            <TempoStep delta={delta}
                       label={`${delta < 0 ? "Decrease" : "Increase"} tempo${Math.abs(delta) === 10 ? " by 10" : ""}`}
                       disabled={delta < 0 ? view().bpm <= MIN_BPM : view().bpm >= MAX_BPM}
                       onStep={() => adjustTempo(delta)} />
          )}
        </div>
        <div class="tempo-scales">
          <button type="button" aria-label="Half tempo" disabled={view().bpm <= MIN_BPM}
                  onClick={() => scaleTempo(.5)}>½ tempo</button>
          <button type="button" aria-label="Double tempo" disabled={view().bpm >= MAX_BPM}
                  onClick={() => scaleTempo(2)}>2× tempo</button>
        </div>
        <p id="hold-hint" class="caption">Tap for precision · Hold to move faster</p>
        <div role="img" class={{ "beat-dots": true, playing: view().playing }}
             aria-label={view().playing ? `Beat ${view().beat + 1} of ${view().beats}` : `${beatCount()} per bar`}>
          <For each={beatNumbers()}>{beat =>
            <span class={{ dot: true, downbeat: view().accent && beat === 1,
                           active: view().playing && view().beat === beat - 1 }} />
          }</For>
        </div>
        <div class="actions">
          <button class="play" type="button" onClick={togglePlayback}>{view().playing ? "Stop" : "Play"}</button>
          <button type="button" aria-describedby="tap-hint" onClick={() => {
            tempoInput.blur();
            dispatch({ Tap: { timestamp_ms: Math.floor(performance.now()) } });
          }}>Tap to set tempo</button>
        </div>
        <p id="tap-hint" class="caption">Tap repeatedly in time with the beat</p>
        <button class="rhythm" type="button" aria-haspopup="dialog" onClick={() => {
          tempoInput.blur();
          rhythmDialog.showModal();
        }}>
          <span id="subdivision-symbol" aria-hidden="true">{SYMBOLS[view().subdivision - 1]}</span>
          <span>{beatCount()} · {SUBDIVISIONS[view().subdivision - 1]} · {view().accent ? "Accent on 1" : "No accent"}</span>
        </button>
      </div>
      <p id="status" role="status">{status()}</p>
      <dialog ref={rhythmDialog} aria-labelledby="settings-title">
        <form method="dialog">
          <h2 id="settings-title">Rhythm</h2>
          <label class="setting">
            Beats per bar
            <select onChange={event => configure({ beats: Number(event.currentTarget.value) })}>
              {BAR_LENGTHS.map(count => <option value={count} selected={view().beats === count}>{count}</option>)}
            </select>
          </label>
          <label class="setting">
            Subdivision
            <select onChange={event => configure({ subdivision: Number(event.currentTarget.value) })}>
              {SUBDIVISIONS.map((name, index) =>
                <option value={index + 1} selected={view().subdivision === index + 1}>{name}</option>
              )}
            </select>
          </label>
          <label class="setting">
            Accent first beat
            <input id="accent" type="checkbox" checked={view().accent}
                   onChange={event => configure({ accent: event.currentTarget.checked })} />
          </label>
          <button class="play done">Done</button>
        </form>
      </dialog>
    </main>
  );
}

const root = document.getElementById("app");
if (!root) throw new Error("Missing metronome app root");
try {
  await init();
  const core = new WebCore();
  root.replaceChildren();
  render(() => <Metronome core={core} />, root);
} catch (error) {
  console.error(error);
  root.replaceChildren();
  render(() => <main><p role="status">Could not load the metronome. Reload the page to try again.</p></main>, root);
}
