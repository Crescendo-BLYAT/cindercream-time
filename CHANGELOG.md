# Changelog

The newest version goes on top. A version's section is the text of its GitHub release and what the update page
shows, so write it for the people who install the app. Start each section with `## 1.2.3`.

Write it the way TailPrint Time's release notes are written: short bold headings for who is affected
(**Android app**, **Windows app**, **Both apps**), then plain bullets that say what you can now do and anything you
have to do for it. Put the names of buttons and settings in bold.

## 1.0.0

**The radio**

- Five stations: **Warm Latte**, **Midnight Bossa**, **After Hours**, **Café Jazz** and **Rainy Ballad**. Drag the needle or tap the dial to tune.
- Rain with far-off thunder, record crackle and café murmur, each on its own lever.
- **Sleep** ends like a café closing: the sound shuts like a door and the cups are put away.
- 34 songs come inside the app, so it plays without internet.

**Android app**

- For phones, and for tablets held sideways.
- A home screen widget, and play controls on the lock screen.
- Android Auto: the stations, the sleep timer and the rain. Turn on **Unknown sources** in Android Auto's developer settings first.
- **Scan QR code** on the About page pairs the phone with your computer, which then sends it fresh songs until it holds at least 100. When the computer is out of reach, the phone shuffles what it has.
- If the connection drops in the middle of a song, the phone throws the half song away and asks for it again.

**Windows app**

- To serve your phone, open About, press **Start**, then **Pair a phone**. Allow it through the firewall when Windows asks.
- The music models (about 11 GB) are downloaded the first time you open it.

**Both apps**

- Works at home on Wi-Fi, and away from home over Tailscale. Songs are only fetched over Wi-Fi, never over mobile data.
- When a new version is out, a banner on the About page opens what changed and downloads it for you.
