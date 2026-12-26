# 心语 AI · Android 离线输入法 1.2

简体中文使用说明见 [使用指南.md](使用指南.md)。这是单独构建的实现，包名为 `cn.xinyu.ime`，可与原先的 `com.lovemaster.keyboard` 并排使用。目标设备为 Android 13 及以上的 POCO F5，ARM64 处理器需支持 ARMv8.2-A 和 dot product。没有为老款 ARM 机型或模拟器提供可安装版本。

## 键盘内回复

在聊天中复制对方的文字，点输入框和左上角的 **粘贴并回复**，键盘直接显示最多三句候选。点一句填入草稿，再手动发送。只在首次启用或使用额外工具时需要打开应用。

## 下载和构建

安装包见 [心语 AI 1.2.0](https://github.com/fraakscyjbfk-art/LoveMasterKeyboard/releases/tag/xinyu-v1.2.0)。完整版内置 Qwen3 0.6B，轻量包可以沿用已准备的本地模型。两种安装包的 SHA-256 见[使用指南](使用指南.md#安装包校验)。

项目在 `Xinyu/` 下，保留仓库原有键盘的构建方式。打开 [Xinyu offline APK](https://github.com/fraakscyjbfk-art/LoveMasterKeyboard/actions/workflows/xinyu.yml)，选择 **Run workflow**。默认包含基础模型，取消勾选可生成轻量包。构建结束后在对应运行的 Artifacts 中下载 **Xinyu-Android**。该工作流只手动触发，使用只读仓库权限，每次在运行环境中生成独立测试签名，无法覆盖其他签名的版本。请勿将自己的签名文件提交到仓库。

以下命令均在 `Xinyu/` 目录中运行。

## Linux 构建

要求 JDK 17、Android SDK Platform 35、Build Tools 35.0.0、NDK 28.2.13676358、CMake 3.22 以上、Ninja、Bash、Python 3、curl、tar、unzip。将 ANDROID_HOME 设为 SDK 根目录。首次构建会在本地创建独立签名，无法覆盖安装这次分发的版本。若已定义 ANDROID_NDK_HOME，确认指向 r28c。

```bash
sdkmanager "platforms;android-35" "build-tools;35.0.0" "ndk;28.2.13676358"
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358"
bash scripts/build.sh
```

产物为 `out/Xinyu-arm64-v8a.apk`。脚本检查下载内容的 SHA-256，采用 Gradle 8.9 发行版内的 Kotlin 1.9.23 编译器、SDK 命令行工具和 CMake。首次构建自动获取依赖。默认使用 .build 作为本地缓存，不会把下载的 0.6B 权重放入源码目录。设环境变量 BUNDLE_MODEL=no 可生成需要手动导入模型的小包。脚本使用本地缓存中的测试密钥进行签名，密钥应留在仓库外。不应在别人提供的未审核仓库里注入签名密钥或访问令牌。

## 功能边界与代码位置

- 主界面、启用入口及手动截图导入由 MainActivity.kt 负责。窗口设置防截屏标志。个别手机系统的预览可能显示黑屏。
- LoveImeService.kt 提供输入法系统服务、26 键、九宫格、基础英文、数字、符号和回复面板。通过 InputConnection.commitText 写入草稿。没有自动发送、无障碍服务、后台剪贴板监听或主动读取微信聊天记录的代码。退格及选区保护会检查当前选区。
- KeyboardReplies.kt 自动选择合适的回复语气，过滤部分人称混淆、重复句和额外日期。键盘只展示候选，应用中的写作设置保留在原来的「写回复」页。粘贴新消息或关闭键盘时使上一次请求失效。
- Lexicon.kt 支持全拼、九宫格、简拼及基本的连续拼音组合。精确短语优先，无法整段匹配时以词长和常用短语进行简单的分段组合。每次展示 14 个新候选。未实现模糊音或自动纠错。可选的重新生成工具在 scripts/lexicon.py 中，依赖版本见文件头。
- Local.kt 负责串行执行推理、导入校验、私有文件和 Android Keystore 加密偏好。编译时固定可导入的模型摘要。仅记录用户手动保存的一段偏好，没有自动学习聊天历史或多联系人记忆库。
- Scenes.kt 提取显式发言人标记、上下文和邀请意向，提供分类及固定短句。Native.kt 负责构造请求、过滤与回退。优选模式在打乱短句顺序后，用单次前向计算得到对应候选字母的相对分数。自由生成使用采样，不依赖候选字母。cpp/jni.cpp 使用 llama.cpp b5400，按请求长度分配上下文，CPU 推理，空闲时卸载模型。输入和响应都有长度限制。轻量模型可能重复、误解人称或添加虚构细节，发送前务必核对。桌面应用单独标记固定短句，键盘将推荐合并为一组。检测到明确拒绝时，部分模式优先给出尊重边界的固定回复。
- Ocr.kt 使用 ONNX Runtime 1.22.0、PP-OCRv4 检测和识别模型。适合横向中文文本，长截图或复杂气泡可能漏字、错行。没有自动区分发言人。
- 组件许可和声明位于 app/src/main/assets/licenses。测试包内的模型为 Qwen3-0.6B 的 Unsloth Q4_K_M 文件，未在本项目微调。1.7B、4B、8B 为可选导入项，未在 POCO F5 上验证其质量、速度、耗电或稳定性。

## 测试

- tests/Checks.kt 检查全拼、简拼、九宫格、连续词组、候选字形、邀约意向、多轮场景、输出过滤和两行合成聊天文字的离线识别。主机运行需要桌面版 ONNX Runtime 1.22.0 和中文字体。
- tests/ModelChecks.kt 在主机上用同一份 JNI 源码和指定的 GGUF 测试排序、自由生成或回退、拒绝场景和取消。需要 JDK 17、CMake、llama.cpp 和原始模型文件。运行时用 java.library.path 指向共享库所在目录。
- tests/XinyuUiTest.java 面向 JUnit 4.13.2 和 Robolectric 4.14.1，使用 Android 13 测试框架和模拟的 InputConnection。传入系统属性 assets 指向 app/src/main/assets。设置 model 指向已校验的 0.6B 绝对路径，并设置 java.library.path 指向主机 JNI 目录，可启用模型复用、连续优选和直接从键盘生成回复的测试。覆盖重复粘贴、已选中草稿、隐私输入框和自动发送防护。测试不依赖用户数据。
- 手工复核建议先在「启用键盘」的练习框里试用。切换 26 键、九宫格、英文，再点「切换」返回系统键盘。确认飞行模式下可生成、主动停止、切换输入框时不残留候选。测试时不使用真实隐私内容。

