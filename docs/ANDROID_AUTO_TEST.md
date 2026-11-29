# Android Auto test checklist

Ye list YouGlideTube ko gaadi mein check karne ke liye hai. Car mein **sirf music (audio)**
chalta hai — video car screen pe nahi aata, ye Android Auto ka rule hai. Gaadi chalte waqt
bhi audio chalta rehta hai, wahi expected hai.

## Phone setup (ek baar)

1. Phone mein latest YouGlideTube APK install karo (GitHub release wala).
2. Phone mein **Android Auto** app kholo → neeche scroll karke **Version** pe **10 baar tap**
   karo, jab tak "Developer mode enabled" toast na aaye.
3. Upar right corner ke **⋮ menu → Developer settings** mein jao → **Unknown sources ON**
   karo. (Sideloaded app — GitHub APK — bina iske car mein nahi dikhega.)
4. Phone ko **restart** karo — Android Auto apni app list cache karta hai.

## Car mein connect karo

- Phone ko car se **USB cable** se connect karo (ya wireless, agar car support kare).
- Car screen pe Android Auto khulne ke baad launcher (apps grid) mein **YouGlideTube** dhoondo.
- Pehle phone pe check kar sakte ho: Android Auto app → ⋮ → **Customize launcher** —
  is list mein YouGlideTube dikhna chahiye. Nahi dikhe to neeche "App nahi dikh raha" dekho.

## Checks (ek-ek karke, jo fail ho use note karo)

1. **App dikhta hai** — car launcher mein YouGlideTube ka icon hai, tap karne pe khulta hai.
2. **Browse** — For You → On Repeat khulta hai; Library → Liked / Downloads / Recent
   khulte hain; Playlists khulta hai; Queue khulta hai. (Pehli baar Playlists khaali
   dikhe to ek baar back jaake dobara kholo — pehle load mein account playlists
   refresh ho rahi hoti hain.)
3. **Play** — kisi list se ek gaana tap karo: bajna shuru hona chahiye, aur uske baad
   list ke aage wale gaane apne aap chalte rehne chahiye (queue continue).
4. **Next / Previous** — car ke controls se next aur previous gaana badalta hai.
5. **Search (type karke)** — car mein search kholo, koi gaana/artist likho, result
   aana chahiye; result tap karne pe bajna chahiye.
6. **Search (bolke)** — steering ka mic dabake bolo: "Hey Google, play *<gaana>* on
   YouGlideTube" — gaana bajna chahiye.
7. **Artwork** — browse list aur now-playing screen dono pe gaane ki photo dikhni chahiye.
8. **Now-playing** — gaane ka title, artist aur album (jab ho) dikhna chahiye.
9. **Gaadi chalte waqt** — gaana bajate hue gaadi chalao: audio chalta rehna chahiye,
   rukna nahi chahiye. Video kabhi nahi aayega — ye expected hai.
10. **Disconnect / reconnect** — cable nikaal ke dobara lagao: app wapas dikhna chahiye.
11. **Bina sign-in** — phone pe app se sign out karke dobara connect karo: car tree
    phir bhi khulna chahiye (local lists + search kaam karein; Playlists sign-out mein
    khaali rehta hai — expected hai).
12. **Offline (optional)** — phone ko airplane mode mein daal ke Downloads se gaana
    bajao: bina internet ke bajna chahiye.

## App nahi dikh raha to

1. Upar wale setup steps dobara check karo — khaas taur pe **Unknown sources ON** hai ya nahi.
2. Phone restart karo, phir Customize launcher mein dekho.
3. APK dobara install karo (purana uninstall karke naya install karna behtar hai).
4. Phir bhi na dikhe to ye bhej do: phone model, Android version, Android Auto version,
   aur Customize launcher list ka screenshot.

## Kya wapas bhejna hai

- Kaun sa step fail hua aur uske bajay kya hua (jaise: "step 3 — gaana tap kiya, kuch nahi baja").
- Agar playback fail ho to app se **diagnostics report** bhej do.
- Agar sab pass ho to bas "sab chal gaya" — phir video-audio mode (gaadi mein video ka
  sirf audio) agla step hoga.

## Bina gaadi ke test (DHU emulator, optional)

Computer pe test karna ho to Android Studio → SDK Manager → SDK Tools → **Android Auto
Desktop Head Unit Emulator** install karo. Phone mein Developer options mein **USB
debugging** ON karo, Android Auto ki Developer settings mein **Start head unit server**
tick karo, phone USB se connect karke `adb forward tcp:5277 tcp:5277` chalao, phir
Desktop Head Unit kholo. Isme car screen ka emulator dikhega aur upar wale saare
checks waise hi kiye ja sakte hain.
