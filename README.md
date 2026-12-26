# LoveMasterKeyboard

## 心语 AI · Android 离线输入法

在聊天里复制对方的话，点键盘的 **粘贴并回复**，从最多三句候选里挑一句填入。由你确认后发送。

[下载心语 AI 1.2 安装包](https://github.com/fraakscyjbfk-art/LoveMasterKeyboard/releases/tag/xinyu-v1.2.0) · [安装与使用](Xinyu/使用指南.md) · [项目源码](Xinyu/)

首次安装选完整版。已经安装同签名心语 AI 且模型可用，选轻量版覆盖升级即可。请在系统里选择「心语 AI」键盘。

## Original LoveMasterKeyboard project

Android offline lightweight romantic reply keyboard (black & gold).

## Build APK
GitHub Actions builds a debug APK on pushes to main. You can also start a build manually from the Actions tab. Download the artifact named **LoveMasterKeyboard-debug**.

## Install
1. Install the APK on Android.
2. Open the app and enable LoveMasterKeyboard under keyboard settings.
3. Select it as the current input method.
4. In an editable text field, tap "读取剪贴板并推荐" for local keyword-based reply suggestions.

## Privacy and limitations
- No Internet permission; keyword matching runs locally.
- Clipboard is read only after the user taps the button.
- This is a phrase/reply assistant, not a full Chinese Pinyin keyboard. Use the system keyboard for normal Pinyin typing.
- Android secure fields and some apps may block third-party keyboards.
