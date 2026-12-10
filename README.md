# Sicnorp

I don't fucking know why I did this

![Sicnorp and Paclonk on an incoming call](docs/llamada.png)

- **Sicnorp**: you neither answer nor decline.
- **Paclonk**: you hang up and call them back. It's a real call, billed to you.

## Phones

Root, LSPosed and Android 11 or newer.

| Phone | Works? |
|---|---|
| Xiaomi 17 Ultra (HyperOS, Android 16) | Yes, tested |
| Google Phone, Android 13 to 16 | Yes, on emulators |
| AOSP dialer | Yes, on an emulator |
| Samsung, Xiaomi with Chinese ROM and others | Untested |

## Install

Install the APK from [Releases](../../releases), enable it in LSPosed for **your call app** and **System UI**, and reboot.

## Build

JDK 17 or newer and Android SDK 35:

```sh
./gradlew :app:assembleRelease
```

## **Use of AI**

Sicnorp and Paclonk were made using Claude, as I wasn't originally planning to upload them to GitHub. However, due to popular demand, here they are. All future work on expanding device compatibility and adding more buttons from the same meme will be programmed by me.
