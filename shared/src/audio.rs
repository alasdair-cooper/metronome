//! Sample-clock synthesis, independent of UI timers and platform audio APIs.
use crate::app::{MAX_BEATS, MAX_BPM, MAX_SUBDIVISION, MIN_BEATS, MIN_BPM, MIN_SUBDIVISION};
use std::f64::consts::TAU;
use std::sync::Mutex;

const SAMPLE_RATE: f64 = 48_000.0;
const CLICK_FRAMES: u32 = 720;

struct Synthesizer {
    phase: f64,
    tick: u32,
    beat: u32,
    rhythm: (u32, u32),
    voice_frame: u32,
    frequency: f64,
    amplitude: f64,
}

impl Default for Synthesizer {
    fn default() -> Self {
        Self {
            phase: 1.0,
            tick: 0,
            beat: 0,
            rhythm: (0, 0),
            voice_frame: CLICK_FRAMES,
            frequency: 0.0,
            amplitude: 0.0,
        }
    }
}

impl Synthesizer {
    fn sample(&mut self, bpm: u32, beats: u32, subdivision: u32, accent: bool) -> i16 {
        if self.rhythm != (beats, subdivision) {
            self.rhythm = (beats, subdivision);
            self.phase = 1.0;
            self.tick = 0;
        }
        if self.phase >= 1.0 {
            self.phase -= 1.0;
            let main = self.tick.is_multiple_of(subdivision);
            self.beat = self.tick / subdivision;
            let downbeat = main && self.beat == 0 && accent;
            self.frequency = if downbeat {
                1_760.0
            } else if main {
                1_100.0
            } else {
                740.0
            };
            self.amplitude = if downbeat {
                0.5
            } else if main {
                0.32
            } else {
                0.14
            };
            self.voice_frame = 0;
            self.tick = (self.tick + 1) % (beats * subdivision);
        }
        self.phase += f64::from(bpm) * f64::from(subdivision) / (60.0 * SAMPLE_RATE);
        if self.voice_frame >= CLICK_FRAMES {
            return 0;
        }
        let t = f64::from(self.voice_frame);
        let envelope = (t / 48.0).min(1.0) * (-t / 120.0).exp();
        let sample = (TAU * self.frequency * t / SAMPLE_RATE).sin() * self.amplitude * envelope;
        self.voice_frame += 1;
        (sample * f64::from(i16::MAX)) as i16
    }
}

/// A native playback session producing 48 kHz mono signed 16-bit PCM.
#[derive(Default)]
pub struct AudioFfi {
    synth: Mutex<Synthesizer>,
}

#[boltffi::export]
impl AudioFfi {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn render(
        &self,
        bpm: u32,
        beats: u32,
        subdivision: u32,
        accent: bool,
        frames: u32,
    ) -> Vec<i16> {
        let mut synth = self.synth.lock().expect("audio renderer lock poisoned");
        (0..frames.min(4_800))
            .map(|_| {
                synth.sample(
                    bpm.clamp(MIN_BPM, MAX_BPM),
                    beats.clamp(MIN_BEATS, MAX_BEATS),
                    subdivision.clamp(MIN_SUBDIVISION, MAX_SUBDIVISION),
                    accent,
                )
            })
            .collect()
    }

    pub fn current_beat(&self) -> u32 {
        self.synth
            .lock()
            .expect("audio renderer lock poisoned")
            .beat
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn pulses_are_sample_spaced_without_accumulating_timer_drift() {
        let mut synth = Synthesizer::default();
        let mut starts = Vec::new();
        for frame in 0..480_000 {
            synth.sample(123, 3, 2, true);
            if synth.voice_frame == 1 {
                starts.push(frame);
            }
        }
        for (tick, frame) in starts.iter().enumerate() {
            let expected = tick as f64 * SAMPLE_RATE * 60.0 / (123.0 * 2.0);
            assert!((*frame as f64 - expected).abs() <= 1.0);
        }
        assert_eq!(starts.len(), 41);
    }

    #[test]
    fn subdivisions_preserve_quarter_note_bpm_and_wrap_the_bar() {
        let mut synth = Synthesizer::default();
        let mut beats = Vec::new();
        for _ in 0..72_002 {
            synth.sample(120, 3, 2, true);
            if synth.voice_frame == 1 {
                beats.push(synth.beat);
            }
        }
        assert_eq!(beats, [0, 0, 1, 1, 2, 2, 0]);
    }

    #[test]
    fn accents_and_subdivisions_are_distinct_and_samples_are_bounded() {
        let renderer = AudioFfi::new();
        let mut peaks = Vec::new();
        for _ in 0..3 {
            let samples: Vec<_> = (0..3)
                .flat_map(|_| renderer.render(300, 3, 2, true, 1_600))
                .collect();
            peaks.push(samples.iter().map(|s| s.abs()).max().unwrap());
        }
        assert!(peaks[0] > peaks[2] && peaks[2] > peaks[1]);
        assert!(peaks[0] < i16::MAX / 2);
    }

    #[test]
    fn tempo_changes_preserve_phase_and_metre_changes_restart_the_bar() {
        let mut synth = Synthesizer::default();
        for _ in 0..12_000 {
            synth.sample(120, 3, 1, true);
        }
        let phase = synth.phase;
        synth.sample(60, 3, 1, true);
        assert!((synth.phase - phase - 1.0 / 48_000.0).abs() < 1e-9);
        synth.sample(60, 4, 2, true);
        assert_eq!((synth.beat, synth.voice_frame), (0, 1));
    }
}
