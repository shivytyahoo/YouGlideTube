# Android Auto test checklist

## Safety

Never watch video while driving. Video in the car is for parked use and for passengers only — the driver must keep their eyes on the road at all times.

Use this list to check YouGlideTube in the car. Music plays in the car through Android Auto,
and video plays on the car screen too — open **Car Video** from the car launcher, read the
safety notice, search for a video and play it. Audio keeps playing while the car is moving,
and that is the expected behaviour.

## Phone setup (one time)

1. Install the latest YouGlideTube APK on your phone (the one from the GitHub release).
2. Open the **Android Auto** app on your phone → scroll down and tap **Version 10 times**,
   until the "Developer mode enabled" toast appears.
3. Open the **⋮ menu → Developer settings** in the top-right corner → turn **Unknown sources ON**.
   (Sideloaded app — the GitHub APK — will not show in the car without this.)
4. **Restart** your phone — Android Auto caches its app list.

## Connect in the car

- Connect your phone to the car with a **USB cable** (or wirelessly, if the car supports it).
- Once Android Auto opens on the car screen, look for **YouGlideTube** in the launcher (apps grid).
- You can check on the phone first: Android Auto app → ⋮ → **Customize launcher** —
  YouGlideTube should be in this list. If it is not, see "If the app does not show up" below.

## Checks (one by one — note any that fail)

1. **App shows up** — YouGlideTube has an icon in the car launcher, and tapping it opens the app.
2. **Browse** — For You → On Repeat opens; Library → Liked / Downloads / Recent open; Playlists opens; Queue opens. (If Playlists looks empty the first time, go back and open it again — account playlists are still refreshing on the first load.)
3. **Play** — tap a song in any list: it should start playing, and the songs after it in the list should keep playing on their own (queue continues).
4. **Next / Previous** — the car's controls move to the next and previous song.
5. **Search (by typing)** — open search in the car, type a song or artist name, results should appear; tapping a result should play it.
6. **Search (by voice)** — press the mic on the steering wheel and say: "Hey Google, play *<song>* on YouGlideTube" — the song should play.
7. **Artwork** — the song's picture should show in the browse list and on the now-playing screen.
8. **Now-playing** — the song's title, artist and album (when available) should be shown.
9. **While driving** — drive with a song playing: the audio should keep playing and not stop. Video also keeps playing on the car screen while driving — that is this test build; the notice in the car says not to watch while driving.
10. **Disconnect / reconnect** — unplug the cable and plug it back in: the app should show up again.
11. **Signed out** — sign out of the app on your phone and connect again: the car tree should still open (local lists + search work; Playlists stays empty when signed out — that is expected).
12. **Offline (optional)** — put your phone in airplane mode and play a song from Downloads: it should play without internet.
13. **Car Video shows up** — the car launcher has a **Car Video** icon; tapping it opens the safety notice.
14. **Video plays** — read the notice, tap "I understand", search for a video and tap it: it should play on the car screen, with play/pause and seek working.
15. **Video while driving** — with a video playing, drive: the video should keep playing on the car screen. The banner at the top reminds you not to watch while driving.

## If the app does not show up

1. Check the setup steps above again — especially whether **Unknown sources** is ON.
2. Restart your phone, then check Customize launcher again.
3. Reinstall the APK (uninstalling the old one and installing the new one is best).
4. If it still does not show up, send this: phone model, Android version, Android Auto version, and a screenshot of the Customize launcher list.

## What to send back

- Which step failed and what happened instead (for example: "step 3 — tapped a song, nothing played").
- If playback fails, send a **diagnostics report** from the app.
- If everything passes, just send "everything works".

## Testing without a car (DHU emulator, optional)

To test on a computer, open Android Studio → SDK Manager → SDK Tools → install the **Android Auto Desktop Head Unit Emulator**. In your phone's Developer options turn **USB debugging** ON, in Android Auto's Developer settings tick **Start head unit server**, connect the phone over USB and run `adb forward tcp:5277 tcp:5277`, then open the Desktop Head Unit. It shows a car-screen emulator where all the checks above can be done the same way.
