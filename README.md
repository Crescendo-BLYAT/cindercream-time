# Cinder&Cream Time

A vintage coffee-house radio for Android and Windows that plays cosy lofi café jazz. It plays offline; the network is only used to fetch songs from your own computer, if you pair one.

- A Deco radio cabinet rendered in 3D, for phones, and for tablets and computers in landscape
- Five stations on a glowing dial: Warm Latte, Midnight Bossa, After Hours, Café Jazz and Rainy Ballad
- 34 songs packed into the app, composed on a computer with ACE-Step. Paired with a computer, the phone keeps at least 100 and up to 2 GB
- A valve that glows with the music
- Keys for play, next and a sleep timer (15, 30, 45 or 60 minutes) that ends like a café closing
- Levers for volume, bass, treble and valve warmth, and for the room: rain with far-off thunder, vinyl crackle and café
- Android Auto, a home screen widget and lock screen controls

Android Auto shows apps installed from outside the Play Store only when **Unknown sources** is on in its developer settings.

## Build

    ./gradlew :app:assembleDebug :app:testDebugUnitTest
    ./gradlew -p windows test

The radio's pictures are rendered with Blender and packed into the apps by `sh tools/radio/render.sh`.

## Fresh songs from your computer

The companion composes new songs with [ACE-Step 1.5](https://github.com/ace-step/ACE-Step-1.5) and hands them to a paired phone over your own network or Tailscale. The Windows app runs it for you: open About, press **Start**, then **Pair a phone**. To run it from the source instead:

1. Put the ACE-Step source in `music-gen/src`, its checkpoints in `music-gen/checkpoints` and its Python environment in `music-gen/venv`, next to this repository. `pip install segno` into that environment, and have `ffmpeg` on the path.
2. Run `pc\Start companion.cmd`. Windows may ask whether Python may accept connections: the phone needs it allowed on private networks.
3. On the phone open the About page (the flask on the radio), press **Scan QR code**, point it at the code and choose **Pair**.

It composes until it holds 100 songs (`--keep`), then keeps 12 unheard (`--per-run`), and past 2 GB the oldest heard make way. A song takes about a minute on a Radeon 880M with AMD's ROCm build of PyTorch, and several on a processor. The phone fetches over Wi-Fi only. Requests need the pairing token; traffic on the local network is plain HTTP (Tailscale encrypts its own).

The packed songs are made with `python pc/make_music.py <ace-step source> <music-gen folder>`.

## Releases and updating

Both apps read `update.json` on `main` (GitHub's release list if that fails) once a day, and show a banner on the
About page when a newer version is out. A release is tagged `v1.2.3`, carries `CinderCreamTime-1.2.3.apk` and
`CinderCreamTime-Setup-1.2.3.exe`, and takes its notes from `CHANGELOG.md`.

## Credits

- Songs: composed with [ACE-Step 1.5](https://github.com/ace-step/ACE-Step-1.5), MIT
- Fonts: Limelight (OFL), Yellowtail (Apache-2.0)
- Textures: [Poly Haven](https://polyhaven.com), CC0
- Room sounds: public domain and CC0 recordings, listed in `app/src/main/assets/licenses/ambience.txt`

Licence texts are in `app/src/main/assets/licenses`.

## License

GPL-3.0. The Ko-fi, PayPal and Reddit logos belong to their owners.
