//! Local voice dictation for the desktop assistant.
//!
//! Audio is captured from the default input device, downmixed to mono, resampled
//! to 16 kHz, and transcribed on-device with whisper.cpp. The tiny English model
//! is downloaded once on first use; audio never leaves the machine.

use std::fs::File;
use std::io::Write;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::mpsc::Sender;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use cpal::traits::{DeviceTrait, HostTrait, StreamTrait};
use whisper_rs::{FullParams, SamplingStrategy, WhisperContext, WhisperContextParameters};

const EN_MODEL_URL: &str =
    "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.en.bin";
const MULTI_MODEL_URL: &str =
    "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.bin";
const TARGET_RATE: u32 = 16_000;
const MAX_SECONDS: u64 = 60;

pub enum DictationEvent {
    Status(String),
    Transcript(String),
    Error(String),
}

pub fn start(stop: Arc<AtomicBool>, sender: Sender<DictationEvent>, lang: String) {
    std::thread::spawn(move || {
        let result = run(&stop, &sender, &lang);
        match result {
            Ok(text) if text.is_empty() => {
                let _ = sender.send(DictationEvent::Error("No speech detected.".to_string()));
            }
            Ok(text) => {
                let _ = sender.send(DictationEvent::Transcript(text));
            }
            Err(error) => {
                let _ = sender.send(DictationEvent::Error(error));
            }
        }
    });
}

fn run(stop: &AtomicBool, sender: &Sender<DictationEvent>, lang: &str) -> Result<String, String> {
    let samples = record(stop)?;
    if samples.len() < TARGET_RATE as usize / 2 {
        return Err("Recording was too short.".to_string());
    }
    let energy = samples.iter().map(|s| s * s).sum::<f32>() / samples.len() as f32;
    if energy < 1.0e-5 {
        return Err("No speech detected.".to_string());
    }
    let _ = sender.send(DictationEvent::Status("Transcribing…".to_string()));
    let model = ensure_model(sender, lang)?;
    transcribe(&samples, &model, lang)
}

fn record(stop: &AtomicBool) -> Result<Vec<f32>, String> {
    let host = cpal::default_host();
    let device = host
        .default_input_device()
        .ok_or_else(|| "No microphone found.".to_string())?;
    let supported = device
        .default_input_config()
        .map_err(|error| format!("Microphone unavailable: {error}"))?;
    let sample_format = supported.sample_format();
    let config: cpal::StreamConfig = supported.into();
    let channels = config.channels.max(1) as usize;
    let rate = config.sample_rate.0;
    let captured = Arc::new(Mutex::new(Vec::<f32>::new()));
    let sink = captured.clone();
    let error_sink = captured.clone();

    let stream = match sample_format {
        cpal::SampleFormat::F32 => device.build_input_stream(
            &config,
            move |data: &[f32], _| {
                if let Ok(mut buffer) = sink.lock() {
                    buffer.extend_from_slice(data);
                }
            },
            move |error| {
                if let Ok(mut buffer) = error_sink.lock() {
                    buffer.clear();
                }
                eprintln!("PocketZap microphone error: {error}");
            },
            None,
        ),
        cpal::SampleFormat::I16 => device.build_input_stream(
            &config,
            move |data: &[i16], _| {
                if let Ok(mut buffer) = sink.lock() {
                    buffer.extend(data.iter().map(|s| *s as f32 / 32_768.0));
                }
            },
            move |error| {
                if let Ok(mut buffer) = error_sink.lock() {
                    buffer.clear();
                }
                eprintln!("PocketZap microphone error: {error}");
            },
            None,
        ),
        cpal::SampleFormat::U16 => device.build_input_stream(
            &config,
            move |data: &[u16], _| {
                if let Ok(mut buffer) = sink.lock() {
                    buffer.extend(data.iter().map(|s| (*s as f32 - 32_768.0) / 32_768.0));
                }
            },
            move |error| {
                if let Ok(mut buffer) = error_sink.lock() {
                    buffer.clear();
                }
                eprintln!("PocketZap microphone error: {error}");
            },
            None,
        ),
        other => return Err(format!("Unsupported microphone format: {other:?}")),
    }
    .map_err(|error| format!("Could not open microphone: {error}"))?;

    stream
        .play()
        .map_err(|error| format!("Could not start microphone: {error}"))?;
    let started = Instant::now();
    while !stop.load(Ordering::Relaxed) && started.elapsed() < Duration::from_secs(MAX_SECONDS) {
        std::thread::sleep(Duration::from_millis(50));
    }
    drop(stream);

    let mixed = captured
        .lock()
        .map_err(|_| "Microphone buffer was poisoned.".to_string())?
        .clone();
    let mono = downmix(&mixed, channels);
    Ok(resample(&mono, rate, TARGET_RATE))
}

fn downmix(samples: &[f32], channels: usize) -> Vec<f32> {
    if channels <= 1 {
        return samples.to_vec();
    }
    samples
        .chunks_exact(channels)
        .map(|frame| frame.iter().sum::<f32>() / channels as f32)
        .collect()
}

fn resample(samples: &[f32], from: u32, to: u32) -> Vec<f32> {
    if from == to || samples.is_empty() {
        return samples.to_vec();
    }
    let ratio = to as f64 / from as f64;
    let out_len = (samples.len() as f64 * ratio).round() as usize;
    let mut output = Vec::with_capacity(out_len);
    for index in 0..out_len {
        let position = index as f64 / ratio;
        let base = position.floor() as usize;
        let fraction = (position - base as f64) as f32;
        let first = samples.get(base).copied().unwrap_or(0.0);
        let second = samples.get(base + 1).copied().unwrap_or(first);
        output.push(first + (second - first) * fraction);
    }
    output
}

fn transcribe(samples: &[f32], model: &Path, lang: &str) -> Result<String, String> {
    let context = WhisperContext::new_with_params(model, WhisperContextParameters::default())
        .map_err(|error| format!("Could not load speech model: {error}"))?;
    let mut state = context
        .create_state()
        .map_err(|error| format!("Could not start transcriber: {error}"))?;
    let mut params = FullParams::new(SamplingStrategy::Greedy { best_of: 1 });
    let whisper_lang = match lang {
        "th" => "th",
        "lo" => "lo",
        _ => "en",
    };
    params.set_language(Some(whisper_lang));
    params.set_translate(false);
    params.set_print_special(false);
    params.set_print_progress(false);
    params.set_print_realtime(false);
    params.set_print_timestamps(false);
    params.set_n_threads(4);
    state
        .full(params, samples)
        .map_err(|error| format!("Transcription failed: {error}"))?;

    let mut text = String::new();
    for segment in state.as_iter() {
        text.push_str(
            segment
                .to_str_lossy()
                .map_err(|error| error.to_string())?
                .trim(),
        );
        text.push(' ');
    }
    Ok(text.trim().to_string())
}

fn ensure_model(sender: &Sender<DictationEvent>, lang: &str) -> Result<PathBuf, String> {
    let use_multi = lang != "en";
    let filename = if use_multi {
        "ggml-tiny.bin"
    } else {
        "ggml-tiny.en.bin"
    };
    let url = if use_multi {
        MULTI_MODEL_URL
    } else {
        EN_MODEL_URL
    };
    let path = model_path(filename).ok_or_else(|| "Could not resolve app data directory.".to_string())?;
    if path
        .metadata()
        .map(|meta| meta.len() > 10_000_000)
        .unwrap_or(false)
    {
        return Ok(path);
    }
    if let Some(parent) = path.parent() {
        std::fs::create_dir_all(parent)
            .map_err(|error| format!("Could not create model directory: {error}"))?;
    }
    let _ = sender.send(DictationEvent::Status(
        "Downloading speech model (first use)…".to_string(),
    ));
    let response = ureq::get(url)
        .call()
        .map_err(|error| format!("Could not download speech model: {error}"))?;
    let mut reader = response.into_reader();
    let partial = path.with_extension("part");
    let mut file =
        File::create(&partial).map_err(|error| format!("Could not save model: {error}"))?;
    std::io::copy(&mut reader, &mut file)
        .map_err(|error| format!("Could not download speech model: {error}"))?;
    file.flush()
        .map_err(|error| format!("Could not save speech model: {error}"))?;
    std::fs::rename(&partial, &path)
        .map_err(|error| format!("Could not finish model download: {error}"))?;
    Ok(path)
}

fn model_path(filename: &str) -> Option<PathBuf> {
    if cfg!(target_os = "windows") {
        std::env::var_os("LOCALAPPDATA")
            .map(PathBuf::from)
            .map(|base| base.join("PocketZap").join("models").join(filename))
    } else {
        let base = std::env::var_os("XDG_DATA_HOME")
            .map(PathBuf::from)
            .or_else(|| {
                std::env::var_os("HOME")
                    .map(|home| PathBuf::from(home).join(".local").join("share"))
            });
        base.map(|path| path.join("pocketzap").join("models").join(filename))
    }
}

#[cfg(test)]
mod tests {
    use super::{downmix, resample};

    #[test]
    fn downmix_averages_stereo_frames() {
        let mono = downmix(&[0.0, 1.0, -1.0, 1.0], 2);
        assert_eq!(mono, vec![0.5, 0.0]);
    }

    #[test]
    fn resample_changes_length_to_target_rate() {
        let input = vec![0.0_f32; 48_000];
        let output = resample(&input, 48_000, 16_000);
        assert_eq!(output.len(), 16_000);
    }
}
