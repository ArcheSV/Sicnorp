# Sicnorp

The missing options for when someone calls you. LSPosed module.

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
