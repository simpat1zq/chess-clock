# Chess Clock

A 3D printed chess clock that uses an Android phone as the display. Pressing the
rocker slides one of two opposite-facing magnets behind the phone, and the app
reads which side is down from the phone's compass sensor.

**Status:** sensor test. The app shows the magnetic field and the detected side.
There is no clock yet.

## Install

Download `chess-clock.apk` from the
[android release](https://github.com/simpat1zq/chess-clock/releases/tag/android)
on the phone and open it. After that, the app checks for new builds when it
starts, and Android asks before installing one.

## Try it

1. Put the phone where it will sit, with the magnets in the left position. Tap **Set left**.
2. Move them to the right position. Tap **Set right**.
3. Move them back and forth. The matching side should light up each time.

The app uses only the part of the field that points straight up and down, so
turning the clock on the table should not affect it. Aim for a difference of
25 µT or more between the two sides; under 10 µT is rejected.

## Builds and signing

Every push that changes `android/` builds, tests and publishes the APK. Builds
need a repository secret named `SIGNING_PASSWORD` with at least 24 random
characters. The first build creates the signing key, encrypts it with that
password and commits it as `android/app/signing.p12`. Keep a copy of the
password: without it, phones that have the app can't take updates.
