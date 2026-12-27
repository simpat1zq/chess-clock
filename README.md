# Chess Clock

A 3D printed chess clock that uses an Android phone as the display. Pressing a
button moves a magnet behind the phone, and the app reads which button is down
from the phone's compass sensor.

## Install

Download `chess-clock.apk` from the
[android release](https://github.com/simpat1zq/chess-clock/releases/tag/android)
on the phone and open it. After that, the app checks for new builds when it
starts, and Android asks before installing one.

## Use it

1. Put the phone in the clock and tap **Set up buttons**. Press left, then right. This is saved.
2. Choose the time under **Settings**: presets, any time per player, different
   times for each player, and increment, delay or Bronstein seconds.
3. Tap **Start**, or press a button to start the other player's clock.

**Pause** stops both clocks. While paused you can adjust either time. Lifting the
phone out also pauses the game, and the lift isn't counted as a move. The app can
be used without the printed clock by switching to **Screen taps** in Settings.

If the phone goes back in a little differently, the readings shift. The app then asks
for each button to be pressed once and lines itself up before the game can go on.

The app uses only the part of the field that points straight up and down, so
turning the clock on the table should not affect it.

## Builds and signing

Every push that changes `android/` builds, tests and publishes the APK. Builds
need a repository secret named `SIGNING_PASSWORD` with at least 24 random
characters. The first build creates the signing key, encrypts it with that
password and commits it as `android/app/signing.p12`. Keep a copy of the
password: without it, phones that have the app can't take updates.

Pushes to other branches are tested, with screenshots printed to the log, and
publish nothing.
