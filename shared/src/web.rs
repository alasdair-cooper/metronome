//! Browser bindings for the shared app and PCM synthesizer.
use crux_core::{
    Core,
    bridge::{Bridge, EffectId, JsonFfiFormat},
};
use wasm_bindgen::prelude::*;

use crate::{Metronome, audio::AudioFfi};

#[wasm_bindgen]
pub struct WebCore(Bridge<Metronome, JsonFfiFormat>);

#[wasm_bindgen]
impl WebCore {
    #[wasm_bindgen(constructor)]
    pub fn new() -> Self {
        Self(Bridge::new(Core::new()))
    }

    pub fn update(&self, event: &str) -> Result<String, JsError> {
        let mut effects = Vec::new();
        self.0.update(event.as_bytes(), &mut effects)?;
        String::from_utf8(effects).map_err(JsError::from)
    }

    pub fn resolve(&self, id: u32, response: &str) -> Result<String, JsError> {
        let mut effects = Vec::new();
        self.0
            .resolve(EffectId(id), response.as_bytes(), &mut effects)?;
        String::from_utf8(effects).map_err(JsError::from)
    }

    pub fn view(&self) -> Result<String, JsError> {
        let mut view = Vec::new();
        self.0.view(&mut view)?;
        String::from_utf8(view).map_err(JsError::from)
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
