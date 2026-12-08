import { createMemo, createSignal, For, onSettled } from "solid-js";
import { render } from "@solidjs/web";
import init, { WebCore } from "../generated/metronome_core.js";
import { Playback } from "./audio.js";
import "./style.css";

const MIN_BPM = 20;
const MAX_BPM = 300;
const BAR_LENGTHS = Array.from({ length: 12 }, (_, index) => index + 1);
const SYMBOLS = ["♩", "♫", "³♫", "♬"];
const SUBDIVISIONS = navigator.language.toLowerCase() === "en-gb"
  ? ["Crotchets", "Quavers", "Triplets", "Semiquavers"]
  : ["Quarter notes", "Eighth notes", "Triplets", "Sixteenth notes"];
const STORAGE_KEY = "metronome.settings";

function readSettings(defaults) {
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEY));
    const isUnsigned = value => Number.isInteger(value) && value >= 0 && value <= 0xffff_ffff;
    if (saved && [saved.bpm, saved.beats, saved.subdivision].every(isUnsigned)
        && typeof saved.accent === "boolean") {
      return saved;
    }
  } catch {
    // The client still works if storage is unavailable or the entry is invalid.
  }
  return defaults;
}

function Metronome({ core }) {
  let currentView = JSON.parse(core.view());
  const presets = currentView.tempo_presets;
  const [view, setView] = createSignal(currentView);
  const [status, setStatus] = createSignal("");
  const beatNumbers = createMemo(() => BAR_LENGTHS.slice(0, view().beats));
  const beatCount = () => `${view().beats} ${view().beats === 1 ? "beat" : "beats"}`;
  let tempoInput;
  let rhythmDialog;

  function dispatch(event) {
    handleRequests(core.update(JSON.stringify(event)));
  }

  function handleRequests(requests) {
    for (const { id, effect } of JSON.parse(requests)) {
      if ("Render" in effect) {
        // Event handlers need the latest view even before Solid commits the DOM update.
        currentView = JSON.parse(core.view());
        setView(currentView);
      } else if (effect.LoadSettings) {
        const settings = readSettings(effect.LoadSettings.defaults);
        handleRequests(core.resolve(id, JSON.stringify(settings)));
      } else if (effect.SaveSettings) {
        try {
          localStorage.setItem(STORAGE_KEY, JSON.stringify(effect.SaveSettings.settings));
        } catch {
          // Storage can be disabled or full.
        }
      } else if (effect.Playback) {
        const operation = effect.Playback;
        if (operation === "Stop") {
          playback.stop();
        } else if (operation.Start) {
          // Invoke start in the Play click handler so Web Audio can use the user gesture.
          void playback.start(operation.Start);
        } else if (operation.Configure) {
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

  function setTempo(bpm) {
    dispatch({ SetTempo: { bpm: Math.max(MIN_BPM, Math.min(MAX_BPM, bpm)) } });
  }

  function adjustTempo(delta) {
    tempoInput.blur();
    dispatch({ AdjustTempo: { delta } });
  }

  function commitTempo(event) {
    const bpm = event.currentTarget.valueAsNumber;
    if (Number.isInteger(bpm) && bpm !== currentView.bpm) setTempo(bpm);
    event.currentTarget.value = currentView.bpm;
  }

  function selectPreset(event) {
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

  function configure(change) {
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
          <button type="button" class="step" aria-label="Decrease tempo"
                  disabled={view().bpm <= MIN_BPM} onClick={() => adjustTempo(-1)}>−</button>
          <input id="tempo" ref={tempoInput} type="number" inputmode="numeric"
                 min={MIN_BPM} max={MAX_BPM} value={view().bpm} aria-label="Tempo in beats per minute"
                 onFocus={event => event.currentTarget.select()} onBlur={commitTempo}
                 onKeyDown={event => {
                   if (event.key === "Escape") event.currentTarget.value = currentView.bpm;
                   if (event.key === "Escape" || event.key === "Enter") event.currentTarget.blur();
                 }} />
          <button type="button" class="step" aria-label="Increase tempo"
                  disabled={view().bpm >= MAX_BPM} onClick={() => adjustTempo(1)}>+</button>
        </div>
        <p class="caption"><span aria-hidden="true">♩ &nbsp;</span>beats per minute</p>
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
