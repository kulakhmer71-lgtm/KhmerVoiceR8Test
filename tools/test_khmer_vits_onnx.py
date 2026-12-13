#!/usr/bin/env python3
"""Download and execute the pinned Khmer VITS ONNX model; fail on silent/invalid audio."""
import argparse
import hashlib
import json
import os
import urllib.request
import wave

import numpy as np
import onnxruntime as ort

MODEL_URL = (
    "https://iany.app/models/sengtha/khmer-tts-female-v2/resolve/main/"
    "khmer_tts_v3.onnx"
)
META_URL = (
    "https://huggingface.co/sengtha/khmer-tts-female-v2/resolve/main/"
    "tts_meta.json"
)
MODEL_SHA256 = "4a7dbd45b74892c83d95bf742d380725c977db481f0163701b519c568d206a12"
SAMPLE_RATE = 22050
TEST_TEXT = "សួស្តី ខ្ញុំស្រឡាញ់ភាសាខ្មែរ។"


def download(url: str, destination: str) -> None:
    request = urllib.request.Request(
        url, headers={"User-Agent": "KhmerVoice-CI/0.3", "Accept-Encoding": "identity"}
    )
    with urllib.request.urlopen(request, timeout=90) as response, open(destination, "wb") as out:
        while True:
            chunk = response.read(1024 * 1024)
            if not chunk:
                break
            out.write(chunk)


def tokenize(text: str, metadata: dict) -> np.ndarray:
    vocab = metadata["vocab"]
    ids = {token: index for index, token in enumerate(vocab)}
    blank = ids[metadata["blank"]]
    tokens = [ids[ch] for ch in text if ch in ids]
    if metadata.get("add_blank", True):
        sequence = [blank]
        for token in tokens:
            sequence.extend((token, blank))
    else:
        sequence = tokens
    if not sequence:
        raise RuntimeError("Test sentence has no supported tokens")
    return np.asarray([sequence], dtype=np.int64)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", default="build/khmer-vits-smoke.wav")
    args = parser.parse_args()

    os.makedirs("build", exist_ok=True)
    model_path = "build/khmer_tts_v3.onnx"
    metadata_path = "build/tts_meta.json"
    download(META_URL, metadata_path)
    download(MODEL_URL, model_path)

    digest = hashlib.sha256()
    with open(model_path, "rb") as model_file:
        for chunk in iter(lambda: model_file.read(1024 * 1024), b""):
            digest.update(chunk)
    actual = digest.hexdigest()
    if actual != MODEL_SHA256:
        raise RuntimeError(f"Model SHA-256 mismatch: {actual}")

    with open(metadata_path, encoding="utf-8") as meta_file:
        metadata = json.load(meta_file)
    if metadata.get("sample_rate") != SAMPLE_RATE:
        raise RuntimeError("Unexpected model sample rate")

    tokens = tokenize(TEST_TEXT, metadata)
    lengths = np.asarray([tokens.shape[1]], dtype=np.int64)
    session = ort.InferenceSession(model_path, providers=["CPUExecutionProvider"])
    input_names = {item.name for item in session.get_inputs()}
    if input_names != {"x", "x_lengths"}:
        raise RuntimeError(f"Unexpected ONNX inputs: {input_names}")
    output = session.run(None, {"x": tokens, "x_lengths": lengths})[0]
    audio = np.asarray(output, dtype=np.float32).squeeze()
    if audio.ndim != 1 or audio.size < SAMPLE_RATE // 4:
        raise RuntimeError(f"Invalid audio shape/length: {audio.shape}")
    if not np.isfinite(audio).all():
        raise RuntimeError("Generated audio contains NaN or infinity")
    peak = float(np.max(np.abs(audio)))
    if peak < 1e-4:
        raise RuntimeError("Generated audio is silent")

    pcm = np.clip(audio, -1.0, 1.0)
    pcm = (pcm * 32767.0).astype("<i2")
    with wave.open(args.output, "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(SAMPLE_RATE)
        wav.writeframes(pcm.tobytes())
    print(
        f"PASS: generated {audio.size} samples ({audio.size / SAMPLE_RATE:.2f}s), "
        f"peak={peak:.4f}, SHA256={actual}, WAV={args.output}"
    )


if __name__ == "__main__":
    main()
