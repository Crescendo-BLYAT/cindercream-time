# Cinder&Cream Time

A vintage, coffee-house radio for Android that plays cozy lofi café jazz, fully offline (no internet permission).

- Tuning dial with four stations, bakelite piano keys, and a valve window that glows with the music
- **Sleep reel**: a tape deck sleep timer (15, 30, 45 or 60 minutes) that fades the music out
- Tone knobs (volume, bass, treble, valve warmth) and room knobs (rain, vinyl crackle, café)
- Home screen widget, lock screen controls, phones and tablets in either orientation

Records go in `app/src/main/assets/music/` as 48 kHz stereo `.m4a`, named `<station>-<title>.m4a`
(stations: `rain`, `bossa`, `keys`, `trio`). **None are included yet.**

## Build

    ./gradlew :app:assembleDebug :app:testDebugUnitTest

## License

GPL-3.0. The Ko-fi, PayPal and Reddit logos belong to their owners.
