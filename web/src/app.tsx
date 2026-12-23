import { createMemo, For } from "solid-js";
import { render } from "@solidjs/web";
import init, { WebCore } from "../generated/metronome_core.js";
import { createMetronome } from "./core";
import type { Rhythm } from "./protocol";
import { TempoStep } from "./tempo-step";
import "./style.css";

const SYMBOLS = ["♩", "♫", "³♫", "♬"];
const SUBDIVISIONS = navigator.language.toLowerCase() === "en-gb"
  ? ["Crotchets", "Quavers", "Triplets", "Semiquavers"]
  : ["Quarter notes", "Eighth notes", "Triplets", "Sixteenth notes"];

const range = (min: number, max: number) =>
  Array.from({ length: max - min + 1 }, (_, index) => min + index);
const subdivisionLabel = (count: number) => SUBDIVISIONS[count - 1] ?? `${count} per beat`;

const Metronome = ({ core }: { core: WebCore }) => {
  const { view, latestView, status, dispatch, togglePlayback } = createMetronome(core);
  const { limits, tempo_presets: presets } = latestView();
  const { min_bpm: minBpm, max_bpm: maxBpm } = limits;
  const barLengths = range(limits.min_beats, limits.max_beats);
  const subdivisions = range(limits.min_subdivision, limits.max_subdivision);
  const beatNumbers = createMemo(() => range(1, view().beats));
  const beatCount = () => `${view().beats} ${view().beats === 1 ? "beat" : "beats"}`;
  let tempoInput!: HTMLInputElement;
  let rhythmDialog!: HTMLDialogElement;

  const setTempo = (bpm: number) => {
    dispatch({ SetTempo: { bpm: Math.max(minBpm, Math.min(maxBpm, bpm)) } });
  };

  const adjustTempo = (delta: number) => {
    tempoInput.blur();
    dispatch({ AdjustTempo: { delta } });
  };

  const scaleTempo = (factor: number) => {
    tempoInput.blur();
    setTempo(Math.round(latestView().bpm * factor));
  };

  const commitTempo = (event: FocusEvent & { currentTarget: HTMLInputElement }) => {
    const bpm = event.currentTarget.valueAsNumber;
    if (Number.isInteger(bpm) && bpm !== latestView().bpm) setTempo(bpm);
    event.currentTarget.value = String(latestView().bpm);
  };

  const selectPreset = (event: Event & { currentTarget: HTMLSelectElement }) => {
    const bpm = Number(event.currentTarget.value);
    tempoInput.blur();
    setTempo(bpm);
    event.currentTarget.selectedIndex = 0;
  };

  const configure = (change: Partial<Rhythm>) => {
    const { beats, subdivision, accent } = latestView();
    dispatch({ Configure: { beats, subdivision, accent, ...change } });
  };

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
                 min={minBpm} max={maxBpm} value={view().bpm} aria-label="Tempo in beats per minute"
                 onFocus={event => event.currentTarget.select()} onBlur={commitTempo}
                 onKeyDown={event => {
                   if (event.key === "Escape") event.currentTarget.value = String(latestView().bpm);
                   if (event.key === "Escape" || event.key === "Enter") event.currentTarget.blur();
                 }} />
        </div>
        <p class="caption"><span aria-hidden="true">♩ &nbsp;</span>beats per minute</p>
        <div class="tempo-rail" role="group" aria-label="Adjust tempo" aria-describedby="hold-hint">
          {[-10, -1, 1, 10].map(delta =>
            <TempoStep delta={delta}
                       label={`${delta < 0 ? "Decrease" : "Increase"} tempo${Math.abs(delta) === 10 ? " by 10" : ""}`}
                       disabled={delta < 0 ? view().bpm <= minBpm : view().bpm >= maxBpm}
                       onStep={() => adjustTempo(delta)} />
          )}
        </div>
        <div class="tempo-scales">
          <button type="button" aria-label="Half tempo" disabled={view().bpm <= minBpm}
                  onClick={() => scaleTempo(.5)}>½ tempo</button>
          <button type="button" aria-label="Double tempo" disabled={view().bpm >= maxBpm}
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
          <button class="play" type="button" onClick={() => {
            tempoInput.blur();
            togglePlayback();
          }}>{view().playing ? "Stop" : "Play"}</button>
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
          <span>{beatCount()} · {subdivisionLabel(view().subdivision)} · {view().accent ? "Accent on 1" : "No accent"}</span>
        </button>
      </div>
      <p id="status" role="status">{status()}</p>
      <dialog ref={rhythmDialog} aria-labelledby="settings-title">
        <form method="dialog">
          <h2 id="settings-title">Rhythm</h2>
          <label class="setting">
            Beats per bar
            <select onChange={event => configure({ beats: Number(event.currentTarget.value) })}>
              {barLengths.map(count => <option value={count} selected={view().beats === count}>{count}</option>)}
            </select>
          </label>
          <label class="setting">
            Subdivision
            <select onChange={event => configure({ subdivision: Number(event.currentTarget.value) })}>
              {subdivisions.map(count =>
                <option value={count} selected={view().subdivision === count}>{subdivisionLabel(count)}</option>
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
};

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
