<div align="center">
<img width="512" height="512" alt="Cinder&amp;Cream Time logo" src="docs/logo.jpg" />
</div>

# Cinder&Cream Time ☕📻

A vintage coffee-house radio that plays cosy lofi café jazz, on your phone, tablet or computer. It plays offline; pair it
with your own computer for fresh songs, at home or away over [Tailscale](https://tailscale.com). Free to use.

| | What it does | Needs |
|---|---|---|
| **Android phone and tablet** | The radio; fetches fresh songs from your computer | Android 10 or later |
| **Windows** | The radio; makes fresh songs and sends them to your phone | 64-bit Windows |

```
app/        the Android app (Kotlin, Jetpack Compose)
windows/    the Windows app and its installer
pc/         the companion that composes songs and serves them to the phone
tools/      renders the radio's pictures
docs/       the privacy policy and the logo
```

## Download
Downloads are on the [**Releases** page](https://github.com/Crescendo-BLYAT/cindercream-time/releases): the Android app
(`CinderCreamTime-<version>.apk`) and the Windows installer (`CinderCreamTime-Setup-<version>.exe`). The first time the
Windows app opens, it downloads the music models (about 11 GB; have about 13 GB free).

Both apps look for a newer release once a day. When there is one, a banner on the About page opens what changed and
downloads it for you. The check reads `update.json` in this repository, with GitHub's release list as the fallback.

## The radio
- A Deco radio cabinet rendered in 3D, for phones, and for tablets and computers in landscape
- Five stations on a glowing dial: Warm Latte, Midnight Bossa, After Hours, Café Jazz and Rainy Ballad
- 34 songs packed into the app, composed on a computer with ACE-Step. Paired with a computer, the phone keeps at least 100 and up to 2 GB
- A valve that glows with the music
- Keys for play, next and a sleep timer (15, 30, 45 or 60 minutes) that ends like a café closing
- Levers for volume, bass, treble and valve warmth, and for the room: rain with far-off thunder, vinyl crackle and café
- Android Auto, a home screen widget and lock screen controls

Android Auto shows apps installed from outside the Play Store only when **Unknown sources** is on in its developer settings.

## Fresh songs from your computer

The companion composes new songs with [ACE-Step 1.5](https://github.com/ace-step/ACE-Step-1.5) and hands them to a paired phone over your own network or Tailscale. The Windows app runs it for you: open About, press **Start brewing**, then **Pair phone**. While the window is open but not brewing it still answers a paired phone, and hands over the songs it already has. To run it from the source instead:

1. On Windows 11, install Python 3.12 and FFmpeg: `winget install Python.Python.3.12 Gyan.FFmpeg`.
2. Run `pc\Start companion.cmd`. The composer's code is in `music-gen`; the first run adds its Python packages, with the PyTorch build for your NVIDIA or AMD graphics card, and downloads the music models. Have about 25 GB free, and keep the clone in a short path. If it is interrupted, run it again and it carries on. Windows may ask whether Python may accept connections: the phone needs it allowed on private networks.
3. On the phone open the About page (the flask on the radio), press **Pair to PC**, point it at the code and choose **Pair**.

It composes until it holds 100 songs (`--keep`), then keeps 12 unheard (`--per-run`), and past 2 GB the oldest heard make way. How long a song takes depends on your hardware: about 7 minutes on a Radeon 880M with AMD's ROCm build of PyTorch, less on a faster graphics card, and longer on a processor alone. The phone fetches over Wi-Fi only. Requests need the pairing token; traffic on the local network is plain HTTP (Tailscale encrypts its own).

Each station has a recipe in `pc/recipes`, named after it on the tuning dial: `warm_latte.json` is Warm Latte. For every song the composer picks one of the recipe's `variations` and uses its `caption`, `bpm` and `key_scale`. Whatever a variation leaves out is taken from the top of the file. Optional `titles` there name the packed songs.

The packed songs are made with `music-gen\venv\Scripts\python pc/make_music.py music-gen/src music-gen`, once `py -3.12 music-gen/prepare.py` has set the folder up.

## Build it yourself

    ./gradlew :app:assembleDebug :app:testDebugUnitTest
    ./gradlew -p windows test

The Windows installer needs JDK 17, [Inno Setup 6](https://jrsoftware.org/isinfo.php), Python 3.12 and FFmpeg:

    py -3.12 music-gen/prepare.py
    ./gradlew -p windows createDistributable
    py -3.12 windows/installer/stage.py
    iscc windows/installer/setup.iss

`iscc` is in Inno Setup's folder. Keep the clone in a short path, under about 60 characters: some of AMD's file names are very long. The installer carries the PyTorch build of the computer it was made on.

The radio's pictures are rendered with Blender and packed into the apps by `sh tools/radio/render.sh`.

## Releases
A release is tagged `v1.2.3` and takes its notes from [`CHANGELOG.md`](CHANGELOG.md).

## Credits

- Songs: composed with [ACE-Step 1.5](https://github.com/ace-step/ACE-Step-1.5), MIT
- Fonts: Limelight (OFL), Yellowtail (Apache-2.0)
- Textures: [Poly Haven](https://polyhaven.com), CC0
- Room sounds: public domain and CC0 recordings, listed in `app/src/main/assets/licenses/ambience.txt`

Licence texts are in `app/src/main/assets/licenses`.

## Google Play build
The Play version of the Android app leaves updating to Google Play, so it cannot install apps itself. Its
[privacy policy](docs/play/privacy-policy.md) says what the app keeps and sends.

## Support ☕
Free to use. If it keeps you company, you can buy me a coffee:
[Ko-fi](https://ko-fi.com/coffeetime_with_crescendo) · [PayPal](https://paypal.me/CrescendoCoffeeTime)

Need help or found a problem? Ask on [r/CrescendoTime](https://www.reddit.com/r/CrescendoTime/).

## License
Cinder&Cream Time is free software under the [GNU General Public License v3.0](LICENSE). You can use, change and share
it; if you share a changed version, you must share its source under the same license. The Ko-fi, PayPal and Reddit logos
belong to their owners.

Made by Crescendo_BLYAT.
