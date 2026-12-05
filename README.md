<div align="right">

**English** · [Русский](README.ru.md)

</div>

<div align="center">

# AI Edge Gallery • cxGenesis

**A custom mod of the Google AI Edge Gallery app, dubbed *cxGenesis*, featuring enhanced capabilities for running AI locally on mobile devices.**

[![Platform](https://img.shields.io/badge/Platform-Android%2012%2B-3DDC84?style=flat&logo=android&logoColor=white)](#)
[![Release](https://img.shields.io/github/v/release/cxvimba/AI-Edge-Gallery-cxGenesis?label=Release&color=blueviolet)](https://github.com/cxvimba/AI-Edge-Gallery-cxGenesis/releases)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)
[![Author](https://img.shields.io/badge/Mod%20by-cxvimba-black?style=flat&logo=github)](https://github.com/cxvimba)

<a href="https://github.com/cxvimba/AI-Edge-Gallery-cxGenesis/releases">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://static.cd-mikusya.ru/downloads/git-logo/download-cxgenesis-dark.png">
    <img src="https://static.cd-mikusya.ru/downloads/git-logo/download-cxgenesis-light.png" alt="Download cxGenesis" width="290">
  </picture>
</a>

</div>


## What's New in cxGenesis

### Performance and Core
* Maximum context window increased from 4K to **32,768** tokens.
* Hardware **GPU** acceleration enabled by default.
* Expanded support for importing third-party models, added a built-in uncensored model, and fixed `Gemma 3 1B` downloading.

### Memory Management and Loop Prevention
* Hidden thinking blocks (`<thought>`) are automatically stripped from history before sending context to the model to save tokens.
* Configurable sliding window of recent messages to maintain high speed and stability in long dialogues.
* Loop interceptor preventing the model from getting stuck in repetitive output loops (Experimental).

### Dialogue Tools
* Editing, deleting, and regenerating messages.
* Manually renaming chats directly in the side menu.
* Convenient export of dialogues in `.md` format for sharing to notes or messengers.
* Real-time HUD display: RAM usage, CPU load, context usage, and generation speed (`tok/s`).

### Background Operation and Privacy
* Model inference continues uninterrupted without resetting when the app is minimized.
* Generation status displayed in the notification shade with haptic vibration feedback upon completion.
* Anonymous analytics removed.

### Backup, Search, and Customization
* Search across all dialogues and messages via the side menu.
* Export and import of the entire dialogue database along with all attached media files.
* Custom chat wallpapers selectable from the gallery with adjustable dimming.
* Built-in settings tool to clear temporary cache files.

### Localization
* Interface, menus, and tooltips fully translated into Russian.


## Screenshots

| Active Chat | Quick Actions in Side Menu |
| :---: | :---: |
| <img width="576" height="1280" alt="image" src="https://github.com/user-attachments/assets/3936375e-3db2-402b-a109-1d8d98b1daf5" /> | <img width="576" height="1280" alt="image" src="https://github.com/user-attachments/assets/646dcd2f-45c7-49bb-95c3-35a74a48d9f1" /> |

| Chat History | Model Configuration | Third-Party Model Overview in Selector |
| :---: | :---: | :---: |
| <img width="576" height="1280" alt="image" src="https://github.com/user-attachments/assets/2fc733db-5143-4def-aa43-ac96f800e0dc" /> | <img width="576" height="1280" alt="image" src="https://github.com/user-attachments/assets/7c094db5-7b26-4d58-bc2d-7b726e97f0f5" /> | <img width="576" height="1280" alt="image" src="https://github.com/user-attachments/assets/b6ad9fc2-b29b-410b-bd74-4972b19c75a5" /> |


## Installation

1. Go to the [**Releases**](https://github.com/cxvimba/AI-Edge-Gallery-cxGenesis/releases) page and download the latest `.apk` file.
2. Install the application on your smartphone.


## Building from Source

1. Clone the repository:
   ```bash
   git clone https://github.com/cxvimba/AI-Edge-Gallery-cxGenesis.git
   ```
2. Open the **`Android/src`** folder in **Android Studio**.
3. Wait for Gradle sync to complete and build the project via **Build => Generate Signed App Bundle or APK...**.


## License and Credits

* Based on the open-source project [**google-ai-edge/gallery**](https://github.com/google-ai-edge/gallery) (Google LLC), licensed under the **Apache License 2.0** (see [LICENSE](LICENSE)).
* Mod developer and contributor: [**cxvimba**](https://github.com/cxvimba).
