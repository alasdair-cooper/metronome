use crux_core::{
    App, Command,
    capability::Operation,
    macros::effect,
    render::{RenderOperation, render},
};
use facet::Facet;
use serde::{Deserialize, Serialize};

pub const MIN_BPM: u32 = 20;
pub const MAX_BPM: u32 = 300;
pub const MIN_BEATS: u32 = 1;
pub const MAX_BEATS: u32 = 12;
pub const MIN_SUBDIVISION: u32 = 1;
pub const MAX_SUBDIVISION: u32 = 4;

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
    Initialize,
    SettingsLoaded(Settings),
    PlaybackInterrupted,
}

#[derive(Facet, Serialize, Deserialize, Clone, Copy, Debug, PartialEq, Eq)]
pub struct Settings {
    pub bpm: u32,
    pub beats: u32,
    pub subdivision: u32,
    pub accent: bool,
}

impl Default for Settings {
    fn default() -> Self {
        Self {
            bpm: 72,
            beats: 3,
            subdivision: 2,
            accent: true,
        }
    }
}

#[derive(Facet, Serialize, Deserialize, Clone, Debug)]
pub struct LoadSettings {
    pub defaults: Settings,
}

impl Operation for LoadSettings {
    type Output = Settings;
}

#[derive(Facet, Serialize, Deserialize, Clone, Debug)]
pub struct SaveSettings {
    pub settings: Settings,
}

impl Operation for SaveSettings {
    type Output = ();
}

#[derive(Facet, Serialize, Deserialize, Clone, Debug)]
#[repr(C)]
pub enum PlaybackOperation {
    Start(Settings),
    Configure(Settings),
    Stop,
}

impl Operation for PlaybackOperation {
    type Output = ();
}

#[effect(facet_typegen)]
#[derive(Debug)]
pub enum Effect {
    Render(RenderOperation),
    LoadSettings(LoadSettings),
    SaveSettings(SaveSettings),
    Playback(PlaybackOperation),
}

#[derive(Default)]
pub struct Model {
    settings: Settings,
    playing: bool,
    beat: u32,
    taps: Vec<u64>,
}

#[derive(Facet, Serialize, Deserialize, Clone, Debug, PartialEq, Eq)]
pub struct ViewModel {
    pub limits: Limits,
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
pub struct Limits {
    pub min_bpm: u32,
    pub max_bpm: u32,
    pub min_beats: u32,
    pub max_beats: u32,
    pub min_subdivision: u32,
    pub max_subdivision: u32,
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
        let previous = model.settings;
        let was_playing = model.playing;
        let restoring = matches!(event, Event::SettingsLoaded(_));
        match event {
            Event::Initialize => {
                return Command::request_from_shell(LoadSettings {
                    defaults: Settings::default(),
                })
                .then_send(Event::SettingsLoaded);
            }
            Event::SettingsLoaded(settings) => {
                model.settings = Settings {
                    bpm: settings.bpm.clamp(MIN_BPM, MAX_BPM),
                    beats: settings.beats.clamp(MIN_BEATS, MAX_BEATS),
                    subdivision: settings.subdivision.clamp(MIN_SUBDIVISION, MAX_SUBDIVISION),
                    accent: settings.accent,
                };
            }
            Event::Start => {
                if !model.playing {
                    model.playing = true;
                    model.beat = 0;
                }
            }
            Event::AdjustTempo { delta } => {
                model.settings.bpm = previous
                    .bpm
                    .saturating_add_signed(delta)
                    .clamp(MIN_BPM, MAX_BPM);
                model.taps.clear();
            }
            Event::SetTempo { bpm } => {
                model.settings.bpm = bpm.clamp(MIN_BPM, MAX_BPM);
                model.taps.clear();
            }
            Event::Configure {
                beats,
                subdivision,
                accent,
            } => {
                model.settings.beats = beats.clamp(MIN_BEATS, MAX_BEATS);
                model.settings.subdivision = subdivision.clamp(MIN_SUBDIVISION, MAX_SUBDIVISION);
                model.settings.accent = accent;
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
                    model.settings.bpm = ((60_000 * intervals + elapsed / 2) / elapsed)
                        .clamp(u64::from(MIN_BPM), u64::from(MAX_BPM))
                        as u32;
                }
            }
            Event::TogglePlayback => {
                model.playing = !model.playing;
                model.beat = 0;
                if !model.playing {
                    model.taps.clear();
                }
            }
            Event::Stop | Event::PlaybackInterrupted => {
                model.playing = false;
                model.beat = 0;
                model.taps.clear();
            }
            Event::Beat { index } => {
                if model.playing {
                    model.beat = index % model.settings.beats;
                }
            }
        }
        let changed = model.settings != previous;
        let mut command = render();
        if changed && !restoring {
            command = command.and(
                Command::notify_shell(SaveSettings {
                    settings: model.settings,
                })
                .into(),
            );
        }
        let playback = match (was_playing, model.playing) {
            (false, true) => Some(PlaybackOperation::Start(model.settings)),
            (true, false) => Some(PlaybackOperation::Stop),
            (true, true) if changed => Some(PlaybackOperation::Configure(model.settings)),
            _ => None,
        };
        if let Some(operation) = playback {
            command = command.and(Command::notify_shell(operation).into());
        }
        command
    }

    fn view(&self, model: &Model) -> ViewModel {
        ViewModel {
            limits: Limits {
                min_bpm: MIN_BPM,
                max_bpm: MAX_BPM,
                min_beats: MIN_BEATS,
                max_beats: MAX_BEATS,
                min_subdivision: MIN_SUBDIVISION,
                max_subdivision: MAX_SUBDIVISION,
            },
            bpm: model.settings.bpm,
            marking: tempo_marking(model.settings.bpm).into(),
            tempo_presets: TEMPO_MARKINGS
                .iter()
                .map(|&(_, name, bpm)| TempoPreset {
                    name: name.into(),
                    bpm,
                })
                .collect(),
            beats: model.settings.beats,
            subdivision: model.settings.subdivision,
            accent: model.settings.accent,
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
        assert!(matches!(
            Metronome.update(event, model).effects().next(),
            Some(Effect::Render(_))
        ));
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
        assert_eq!(model.settings.bpm, MIN_BPM);
        send(&mut model, Event::AdjustTempo { delta: i32::MAX });
        assert_eq!(model.settings.bpm, MAX_BPM);
        send(&mut model, Event::SetTempo { bpm: 0 });
        assert_eq!(model.settings.bpm, MIN_BPM);
        send(
            &mut model,
            Event::Configure {
                beats: 99,
                subdivision: 0,
                accent: false,
            },
        );
        assert_eq!(
            model.settings,
            Settings {
                bpm: MIN_BPM,
                beats: 12,
                subdivision: 1,
                accent: false,
            }
        );
    }

    #[test]
    fn restores_without_saving_and_only_persists_changed_settings() {
        let mut model = Model::default();
        let mut initialize = Metronome.update(Event::Initialize, &mut model);
        let Some(Effect::LoadSettings(mut request)) = initialize.effects().next() else {
            panic!("expected a settings load");
        };
        assert_eq!(request.operation.defaults, Settings::default());
        request
            .resolve(Settings {
                bpm: 96,
                beats: 14,
                subdivision: 0,
                accent: false,
            })
            .unwrap();

        let restored = initialize.events().next().unwrap();
        Metronome.update(restored, &mut model).expect_only_render();
        assert_eq!(
            model.settings,
            Settings {
                bpm: 96,
                beats: 12,
                subdivision: 1,
                accent: false,
            }
        );

        Metronome
            .update(Event::SetTempo { bpm: 96 }, &mut model)
            .expect_only_render();
        let mut adjust = Metronome.update(Event::AdjustTempo { delta: 1 }, &mut model);
        let effects: Vec<_> = adjust.effects().collect();
        assert!(matches!(
            effects.as_slice(),
            [Effect::Render(_), Effect::SaveSettings(request)]
                if request.operation.settings == Settings { bpm: 97, ..model.settings }
        ));
    }

    #[test]
    fn tap_tempo_averages_recent_intervals() {
        let mut model = Model::default();
        for timestamp_ms in [0, 500, 1_010, 1_500] {
            send(&mut model, Event::Tap { timestamp_ms });
        }
        assert_eq!(model.settings.bpm, 120);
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
        assert_eq!(model.settings.bpm, 120);
        send(&mut model, Event::AdjustTempo { delta: 1 });
        assert!(model.taps.is_empty());
    }

    #[test]
    fn stop_ignores_late_beats_and_restart_begins_at_the_downbeat() {
        let mut model = Model::default();
        let mut start = Metronome.update(Event::Start, &mut model);
        assert!(matches!(
            start.effects().collect::<Vec<_>>().as_slice(),
            [Effect::Render(_), Effect::Playback(request)]
                if matches!(request.operation, PlaybackOperation::Start(settings) if settings == model.settings)
        ));
        send(&mut model, Event::Beat { index: 2 });
        Metronome
            .update(Event::Start, &mut model)
            .expect_only_render();
        assert_eq!(model.beat, 2);
        let mut adjust = Metronome.update(Event::AdjustTempo { delta: 1 }, &mut model);
        assert!(matches!(
            adjust.effects().collect::<Vec<_>>().as_slice(),
            [Effect::Render(_), Effect::SaveSettings(_), Effect::Playback(request)]
                if matches!(request.operation, PlaybackOperation::Configure(settings) if settings == model.settings)
        ));
        let mut interrupted = Metronome.update(Event::PlaybackInterrupted, &mut model);
        assert!(matches!(
            interrupted.effects().collect::<Vec<_>>().as_slice(),
            [Effect::Render(_), Effect::Playback(request)]
                if matches!(request.operation, PlaybackOperation::Stop)
        ));
        send(&mut model, Event::Beat { index: 1 });
        assert_eq!(model.beat, 0);
        assert!(!model.playing);
        send(&mut model, Event::Start);
        assert!(model.playing);
        assert_eq!(model.beat, 0);
    }
}
