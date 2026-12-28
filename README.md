# Cinder&Cream Time

A vintage, coffee-house radio for Android that plays cozy lofi café jazz. It plays offline; the network is only used to fetch records from your own computer, if you pair one.

- A wooden radio cabinet that fits phones and tablets in either orientation without scrolling
- A glowing oval frequency window on an aged walnut cabinet, with four stations: Rainy Ballad, Midnight Bossa, Warm Keys, Late Trio. Tap or sweep across it to tune
- Rainy Ballad and Warm Keys are made on the phone while they play: an AI model writes the tune, code plays bass, drums and comping. Midnight Bossa and Late Trio play records composed on a computer with ACE-Step and packed into the app
- Paired with a computer, all four stations get fresh records, up to 500 MB kept on the phone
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

## Fresh records from your computer

The companion composes new records with [ACE-Step 1.5](https://github.com/ace-step/ACE-Step-1.5) and hands them to a paired phone over your own network or Tailscale.

1. Put the ACE-Step source in `music-gen/src`, its checkpoints in `music-gen/checkpoints` and its Python environment in `music-gen/venv`, next to this repository. `pip install segno` into that environment, and have `ffmpeg` on the path.
2. Run `pc\Start companion.cmd`. Windows may ask whether Python may accept connections: the phone needs it allowed on private networks.
3. On the phone open the About page (the flask), press **Scan QR code**, point it at the code and choose **Pair**. In the Windows app the code is on its About page too: **Start**, then **Pair a phone**.

Each run composes 12 new records (`--per-run`): about an hour on a processor, or about a quarter of an hour on an AMD graphics chip with AMD's ROCm build of PyTorch installed (`torch[device-gfx1150]` from stable.repo.amd.com/rocm/whl-next for a Radeon 880M/890M), and each reaches the phone as it is finished; past 500 MB the oldest make way. The phone fetches over Wi-Fi only, and plays what it has kept when the computer is away. Requests need the pairing token; traffic on the local network is plain HTTP (Tailscale encrypts its own).

The packed records are made with `python pc/make_music.py <ace-step source> <music-gen folder>`.

## Releases and updating

Both apps read `update.json` on `main` (GitHub's release list if that fails) once a day, and show a banner on the
About page when a newer version is out. A release is tagged `v1.2.3`, carries `CinderCreamTime-1.2.3.apk` and
`CinderCreamTime-Setup-1.2.3.exe`, and takes its notes from `CHANGELOG.md`. While this repository is private the apps
cannot see its releases, so no banner appears.

`Release.cmd` builds both files into `dist/<version>` and publishes nothing. It signs the APK with
`cindercream-time.zip` (the key and its `signing.properties`) from `X:\My Drive\CrescendoTime\GitHub signing keys`.

## Credits

- Music model: [skytnt/midi-model-tv2o-medium](https://huggingface.co/skytnt/midi-model-tv2o-medium), Apache-2.0
- Records: composed with [ACE-Step 1.5](https://github.com/ace-step/ACE-Step-1.5), MIT
- Instrument sounds: [GeneralUser GS](https://github.com/mrbumpy409/GeneralUser-GS) by S. Christian Collins
- Fonts: Limelight (OFL), Yellowtail (Apache-2.0)
- Textures: [Poly Haven](https://polyhaven.com), CC0

Licence texts are in `app/src/main/assets/licenses`.

## License

GPL-3.0. The Ko-fi, PayPal and Reddit logos belong to their owners.
