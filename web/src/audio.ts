import { WebAudio } from "../generated/metronome_core.js";
import type { Settings } from "./protocol";

interface Session {
  settings: Settings;
  synth: WebAudio;
  sources: Set<AudioBufferSourceNode>;
  beats: { time: number; index: number }[];
  nextTime: number;
  lastBeat?: number;
  timer?: number;
  animation?: number;
}

// The shared synthesizer emits 48 kHz PCM. Web Audio resamples to the device rate.
const SAMPLE_RATE = 48_000;
const FRAMES = 480;
const LOOKAHEAD = 0.10;
const START_LEAD = 0.02;

export class Playback {
  #context?: AudioContext;
  #session?: Session;

  constructor(
    private readonly onBeat: (index: number) => void,
    private readonly onError: (message: string) => void,
  ) {}

  async start(settings: Settings) {
    let startingSession: Session | undefined;
    try {
      if (!this.#context || this.#context.state === "closed") {
        const context = new AudioContext();
        context.addEventListener("statechange", () => {
          if (context === this.#context && this.#session?.timer !== undefined && context.state !== "running") {
            this.onError("Audio was interrupted. Press Play to restart.");
          }
        });
        this.#context = context;
      }
      const context = this.#context;
      const session: Session = { settings, synth: new WebAudio(), sources: new Set(), beats: [], nextTime: 0 };
      this.#session = startingSession = session;
      await context.resume();
      if (this.#session !== session) return;

      session.nextTime = context.currentTime + START_LEAD;
      const schedule = () => {
        try {
          this.#schedule(session, context);
        } catch (error) {
          this.#fail(error);
        }
      };
      const showBeat = () => {
        const timestamp = context.getOutputTimestamp?.();
        const outputTime = timestamp?.contextTime !== undefined && (timestamp.performanceTime ?? 0) > 0
          ? timestamp.contextTime : context.currentTime;
        let beat;
        while (session.beats.length && session.beats[0].time <= outputTime) {
          beat = session.beats.shift()?.index;
        }
        if (beat !== undefined) this.onBeat(beat);
        session.animation = requestAnimationFrame(showBeat);
      };
      session.timer = setInterval(schedule, 25);
      session.animation = requestAnimationFrame(showBeat);
      schedule();
    } catch (error) {
      if (this.#session === startingSession) this.#fail(error);
    }
  }

  configure(settings: Settings) {
    if (this.#session) this.#session.settings = settings;
  }

  #schedule(session: Session, context: AudioContext) {
    const { bpm, beats, subdivision, accent } = session.settings;
    const now = context.currentTime;
    // After a long main-thread pause, resume from the next sample without queuing
    // an audible burst of clicks whose scheduled times have already passed.
    if (session.nextTime < now) session.nextTime = now + START_LEAD;
    while (session.nextTime < now + LOOKAHEAD) {
      const samples = session.synth.render(bpm, beats, subdivision, accent, FRAMES);
      const index = session.synth.beat();
      const buffer = context.createBuffer(1, samples.length, SAMPLE_RATE);
      buffer.copyToChannel(Float32Array.from(samples, sample => sample / 32_768), 0);
      const source = context.createBufferSource();
      source.buffer = buffer;
      source.connect(context.destination);
      source.addEventListener("ended", () => {
        source.disconnect();
        session.sources.delete(source);
      }, { once: true });
      source.start(session.nextTime);
      session.sources.add(source);
      session.nextTime += buffer.duration;
      if (index !== session.lastBeat) {
        session.beats.push({ time: session.nextTime, index });
        session.lastBeat = index;
      }
    }
  }

  #fail(error: unknown) {
    console.error(error);
    this.onError("Could not play audio. Press Play to try again.");
  }

  stop() {
    const session = this.#session;
    if (!session) return;
    this.#session = undefined;
    clearInterval(session.timer);
    if (session.animation !== undefined) cancelAnimationFrame(session.animation);
    for (const source of session.sources) {
      source.stop();
      source.disconnect();
    }
    session.sources.clear();
    session.synth.free();
  }
}
