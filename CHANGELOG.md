# Changelog

The newest version goes on top. A version's section is the text of its GitHub release and what the update page
shows, so write it for the people who install the app. Start each section with `## 1.2.3`.

Write it the way TailPrint Time's release notes are written: short bold headings for who is affected
(**Android app**, **Windows app**, **Both apps**), then plain bullets that say what you can now do and anything you
have to do for it. Put the names of buttons and settings in bold.

## 1.0.3

**Both apps**

- The radio has aged. The brass is older and softer, the dial is stained parchment under new glass, the speaker is covered in burlap, and the panel behind the levers is wood.
- Buttons, pop-ups, the first-time guide and the update page have the same older brass and darker walnut.

**Android app**

- The home screen widget and the picture in Android Auto have the aged look too.

**Windows app**

- The radio keeps its proportions when you resize the window, and walnut fills the space around it.

## 1.0.2

**Windows app**

- Pairing no longer needs you to answer a question about Python. The installer lets your phone through Windows Firewall for you: Windows asks once whether to allow changes, and you choose **Yes**.
- If you choose **No**, everything else still works. Windows will then ask about Python when you brew or pair a phone, and you choose **Allow**.

**Android app**

- The home screen widget is now the radio itself, four by four. The needle points at your station, the dial glows while it plays and goes dark when it is off, and **Play**, **Next** and **Sleep** are the same keys as in the app. Tap a station on the dial to tune in. If you already have the widget, remove it and add it again to get the new size.
- Android Auto shows the new dial on its walnut, and the needle points at the station you are playing.
- The radio keeps its proportions on every screen. Walnut fills the space around it, also behind the status bar and the navigation bar.
- Phones stay upright and tablets stay on their side.

## 1.0.1

**Both apps**

- The dial looks like an old radio's: vintage orange card, curved glass, and a small warm light under the needle whenever the radio is on.
- Buttons, pop-ups and the update page share one look: dark walnut with a brass rim.
- The first time you open the app, a short guide points out the dial (drag the needle, or tap a station) and the flask.

**Android app**

- The flask in the title shows your computer. Dark: not connected. Lit: connected. Lit with rising steam: connected and brewing new songs.
- The About page tells you when your computer is on but not brewing.
- **Scan QR code** is now **Pair to PC**, in the brass style of the Windows app's buttons. Once you are paired it turns into **Unpair**, and asks before it unpairs.
- **Clear records** is gone. The app already keeps its songs within 2 GB by itself.

**Windows app**

- A brass plate under the title says whether new songs are being brewed. If not, tap the flask to start.
- **Start brewing**, **Pair phone** and the new **Check update** are always in view on the About page, and a plain line says how the brew is going.
- You can pair a phone without brewing. Once a phone has been paired, it gets the songs you already have whenever this window is open.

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
