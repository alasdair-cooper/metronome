use crux_core::{
    App, Command,
    macros::effect,
    render::{RenderOperation, render},
};
use facet::Facet;
use serde::{Deserialize, Serialize};

pub const MIN_BPM: u32 = 20;
pub const MAX_BPM: u32 = 300;

#[derive(Facet, Serialize, Deserialize, Clone, Debug)]
#[repr(C)]
pub enum Event {
    Start,
    AdjustTempo {
        delta: i32,
    },
    SetTempo {
        bpm: u32,
    },
    Configure {
        beats: u32,
        subdivision: u32,
        accent: bool,
    },
    Tap {
        timestamp_ms: u64,
    },
    TogglePlayback,
    Stop,
    Beat {
        index: u32,
    },
}

#[effect(facet_typegen)]
#[derive(Debug)]
pub enum Effect {
    Render(RenderOperation),
}

pub struct Model {
    bpm: u32,
    beats: u32,
    subdivision: u32,
    accent: bool,
    playing: bool,
    beat: u32,
    taps: Vec<u64>,
}

impl Default for Model {
    fn default() -> Self {
        Self {
            bpm: 72,
            beats: 3,
            subdivision: 2,
            accent: true,
            playing: false,
            beat: 0,
            taps: Vec::new(),
        }
    }
}

#[derive(Facet, Serialize, Deserialize, Clone, Debug, PartialEq, Eq)]
pub struct ViewModel {
    pub bpm: u32,
    pub marking: String,
    pub tempo_presets: Vec<TempoPreset>,
    pub beats: u32,
    pub subdivision: u32,
    pub accent: bool,
    pub playing: bool,
    pub beat: u32,
    pub tap_count: u32,
}

#[derive(Facet, Serialize, Deserialize, Clone, Debug, PartialEq, Eq)]
pub struct TempoPreset {
    pub name: String,
    pub bpm: u32,
}

#[derive(Default)]
pub struct Metronome;

impl App for Metronome {
    type Event = Event;
    type Model = Model;
    type ViewModel = ViewModel;
    type Effect = Effect;

    fn update(&self, event: Event, model: &mut Model) -> Command<Effect, Event> {
        match event {
            Event::Start => {
                if !model.playing {
                    model.playing = true;
                    model.beat = 0;
                }
            }
            Event::AdjustTempo { delta } => {
                model.bpm = model
                    .bpm
                    .saturating_add_signed(delta)
                    .clamp(MIN_BPM, MAX_BPM);
                model.taps.clear();
            }
            Event::SetTempo { bpm } => {
                model.bpm = bpm.clamp(MIN_BPM, MAX_BPM);
                model.taps.clear();
            }
            Event::Configure {
                beats,
                subdivision,
                accent,
            } => {
                model.beats = beats.clamp(1, 12);
                model.subdivision = subdivision.clamp(1, 4);
                model.accent = accent;
                model.beat = 0;
            }
            Event::Tap { timestamp_ms } => {
                if model
                    .taps
                    .last()
                    .is_some_and(|last| timestamp_ms <= *last || timestamp_ms - last > 3_000)
                {
                    model.taps.clear();
                }
                model.taps.push(timestamp_ms);
                if model.taps.len() > 6 {
                    model.taps.remove(0);
                }
                if model.taps.len() >= 2 {
                    let intervals = model.taps.len() as u64 - 1;
                    let elapsed = timestamp_ms - model.taps[0];
                    model.bpm = ((60_000 * intervals + elapsed / 2) / elapsed)
                        .clamp(u64::from(MIN_BPM), u64::from(MAX_BPM))
                        as u32;
                }
            }
            Event::TogglePlayback => {
                model.playing = !model.playing;
                model.beat = 0;
            }
            Event::Stop => {
                model.playing = false;
                model.beat = 0;
                model.taps.clear();
            }
            Event::Beat { index } => {
                if model.playing {
                    model.beat = index % model.beats;
                }
            }
        }
        render()
    }

    fn view(&self, model: &Model) -> ViewModel {
        ViewModel {
            bpm: model.bpm,
            marking: tempo_marking(model.bpm).into(),
            tempo_presets: TEMPO_MARKINGS
                .iter()
                .map(|&(_, name, bpm)| TempoPreset {
                    name: name.into(),
                    bpm,
                })
                .collect(),
            beats: model.beats,
            subdivision: model.subdivision,
            accent: model.accent,
            playing: model.playing,
            beat: model.beat,
            tap_count: model.taps.len() as u32,
        }
    }
}

// Upper limit, marking, and suggested BPM. Conventional ranges overlap.
const TEMPO_MARKINGS: [(u32, &str, u32); 8] = [
    (39, "Grave", 30),
    (59, "Largo", 50),
    (75, "Adagio", 72),
    (107, "Andante", 92),
    (119, "Moderato", 112),
    (167, "Allegro", 140),
    (199, "Presto", 184),
    (MAX_BPM, "Prestissimo", 220),
];

fn tempo_marking(bpm: u32) -> &'static str {
    TEMPO_MARKINGS
        .iter()
        .find(|&&(limit, _, _)| bpm <= limit)
        .expect("model tempo is within bounds")
        .1
}

#[cfg(test)]
mod tests {
    use super::*;
    fn send(model: &mut Model, event: Event) {
        Metronome.update(event, model).expect_only_render();
    }

    #[test]
    fn starts_with_the_study_configuration_and_no_audio() {
        let view = Metronome.view(&Model::default());
        assert_eq!((view.bpm, view.beats, view.subdivision), (72, 3, 2));
        assert_eq!(view.marking, "Adagio");
        assert!(view.accent);
        assert!(!view.playing);
    }

    #[test]
    fn tempo_and_configuration_are_bounded_at_the_core_boundary() {
        let mut model = Model::default();
        send(&mut model, Event::AdjustTempo { delta: i32::MIN });
        assert_eq!(model.bpm, MIN_BPM);
        send(&mut model, Event::AdjustTempo { delta: i32::MAX });
        assert_eq!(model.bpm, MAX_BPM);
        send(&mut model, Event::SetTempo { bpm: 0 });
        assert_eq!(model.bpm, MIN_BPM);
        send(
            &mut model,
            Event::Configure {
                beats: 99,
                subdivision: 0,
                accent: false,
            },
        );
        assert_eq!(
            (model.beats, model.subdivision, model.accent),
            (12, 1, false)
        );
    }

    #[test]
    fn tap_tempo_averages_recent_intervals() {
        let mut model = Model::default();
        for timestamp_ms in [0, 500, 1_010, 1_500] {
            send(&mut model, Event::Tap { timestamp_ms });
        }
        assert_eq!(model.bpm, 120);
        for timestamp_ms in [2_000, 2_500, 3_000, 3_500] {
            send(&mut model, Event::Tap { timestamp_ms });
        }
        assert_eq!(model.taps.len(), 6);
    }

    #[test]
    fn taps_reset_after_a_gap_or_non_monotonic_clock() {
        let mut model = Model::default();
        for timestamp_ms in [1_000, 1_000, 900, 5_000] {
            send(&mut model, Event::Tap { timestamp_ms });
            assert_eq!(model.taps.len(), 1);
        }
        send(
            &mut model,
            Event::Tap {
                timestamp_ms: 5_500,
            },
        );
        assert_eq!(model.bpm, 120);
        send(&mut model, Event::AdjustTempo { delta: 1 });
        assert!(model.taps.is_empty());
    }

    #[test]
    fn stop_ignores_late_beats_and_restart_begins_at_the_downbeat() {
        let mut model = Model::default();
        send(&mut model, Event::Start);
        send(&mut model, Event::Beat { index: 2 });
        send(&mut model, Event::Start);
        assert_eq!(model.beat, 2);
        send(&mut model, Event::Stop);
        send(&mut model, Event::Beat { index: 1 });
        assert_eq!(model.beat, 0);
        assert!(!model.playing);
        send(&mut model, Event::Start);
        assert!(model.playing);
        assert_eq!(model.beat, 0);
    }
}
