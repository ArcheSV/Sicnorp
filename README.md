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
| Others with Google Phone | Should work |
| Xiaomi with Chinese ROM | Untested |
| Samsung | No |

## Install

Install the APK from [Releases](../../releases), enable it in LSPosed for **Phone** and **System UI**, and reboot.

## Build

JDK 17 or newer and Android SDK 35:

```sh
./gradlew :app:assembleRelease
```

## **Use of AI**

Sicnorp and Panclock were made using Claude, as I wasn't originally planning to upload them to GitHub. However, due to popular demand, here they are. All future work on expanding device compatibility and adding more buttons from the same meme will be programmed by me.
