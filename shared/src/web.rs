//! Browser bindings for the shared app and PCM synthesizer.
use crux_core::Core;
use wasm_bindgen::prelude::*;

use crate::{Metronome, audio::AudioFfi};

#[wasm_bindgen]
pub struct WebCore(Core<Metronome>);

#[wasm_bindgen]
impl WebCore {
    #[wasm_bindgen(constructor)]
    pub fn new() -> Self {
        Self(Core::new())
    }

    pub fn update(&self, event: &str) -> Result<String, JsError> {
        // All current effects are render requests; return the fresh view directly.
        self.0.process_event(serde_json::from_str(event)?);
        self.view()
    }

    pub fn view(&self) -> Result<String, JsError> {
        Ok(serde_json::to_string(&self.0.view())?)
    }
}

#[wasm_bindgen]
pub struct WebAudio(AudioFfi);

#[wasm_bindgen]
impl WebAudio {
    #[wasm_bindgen(constructor)]
    pub fn new() -> Self {
        Self(AudioFfi::new())
    }

    pub fn render(
        &self,
        bpm: u32,
        beats: u32,
        subdivision: u32,
        accent: bool,
        frames: u32,
    ) -> Vec<i16> {
        self.0.render(bpm, beats, subdivision, accent, frames)
    }

    pub fn beat(&self) -> u32 {
        self.0.current_beat()
    }
}
