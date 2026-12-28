# Cinder&Cream Time

A vintage, coffee-house radio for Android that plays cozy lofi café jazz, fully offline (no internet permission).

- A wooden radio cabinet that fits phones and tablets in either orientation without scrolling
- A glowing oval frequency window on an aged walnut cabinet, with four stations: Rainy Ballad, Midnight Bossa, Warm Keys, Late Trio. Tap or sweep across it to tune
- Music made on the phone while it plays: an AI model writes the piano and lead, code plays bass, drums and comping
- A valve tube window that glows with the music
- Ivory keys for play, next and a sleep timer (15, 30, 45 or 60 minutes)
- Ivory-handled slide levers for volume, bass, treble and valve warmth, and for the room: rain, vinyl crackle and café
- Home screen widget and lock screen controls

## Build

The AI model and instrument sounds are too large for git, so fetch them once first:

    pip install onnx onnxruntime
    python tools/fetch_models.py
    ./gradlew :app:assembleDebug :app:testDebugUnitTest

Set `SAMPLES=1` when testing to write a sample of each station to `app/build/samples`.
The radio's artwork is rendered with `tools/render_radio.py` (Blender) and packed with `tools/pack_art.py`.

## Credits

- Music model: [skytnt/midi-model-tv2o-medium](https://huggingface.co/skytnt/midi-model-tv2o-medium), Apache-2.0
- Instrument sounds: [GeneralUser GS](https://github.com/mrbumpy409/GeneralUser-GS) by S. Christian Collins
- Fonts: Limelight (OFL), Yellowtail (Apache-2.0)
- Textures: [Poly Haven](https://polyhaven.com), CC0

Licence texts are in `app/src/main/assets/licenses`.

## License

GPL-3.0. The Ko-fi, PayPal and Reddit logos belong to their owners.
