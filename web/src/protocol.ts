// JSON exchanged with the Rust Crux bridge in shared/src/web.rs.
export interface Settings {
  bpm: number;
  beats: number;
  subdivision: number;
  accent: boolean;
}

export type Rhythm = Omit<Settings, "bpm">;

export interface ViewModel extends Settings {
  limits: {
    min_bpm: number;
    max_bpm: number;
    min_beats: number;
    max_beats: number;
    min_subdivision: number;
    max_subdivision: number;
  };
  marking: string;
  tempo_presets: { name: string; bpm: number }[];
  playing: boolean;
  beat: number;
  tap_count: number;
}

export type AppEvent =
  | "Initialize" | "Stop" | "TogglePlayback" | "PlaybackInterrupted"
  | { Beat: { index: number } }
  | { AdjustTempo: { delta: number } }
  | { SetTempo: { bpm: number } }
  | { Configure: Rhythm }
  | { Tap: { timestamp_ms: number } };

type PlaybackOperation = "Stop" | { Start: Settings } | { Configure: Settings };

export interface Request {
  id: number;
  effect:
    | { Render: unknown }
    | { LoadSettings: { defaults: Settings } }
    | { SaveSettings: { settings: Settings } }
    | { Playback: PlaybackOperation };
}
