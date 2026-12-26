# 心语 AI 1.2.0 发布文件

安装包在 [GitHub Releases](https://github.com/fraakscyjbfk-art/LoveMasterKeyboard/releases/tag/xinyu-v1.2.0) 页面。两份安装包对应主分支提交 [1cd0118](https://github.com/fraakscyjbfk-art/LoveMasterKeyboard/commit/1cd011812ba84c89ef846464689efa49b32942ac)。

此发布分支保留两份已签名安装包的公共数据和签名，不含签名私钥。压缩包分卷包含轻量版文件和完整版中位于内置模型前后的原始字节。内置模型由脚本从指定版本下载并核验，仓库无需保存 397 MB 的模型副本。

如需复核，安装 Android SDK Build Tools 并设置 ANDROID_HOME。在 Linux 上运行 `bash Xinyu/release/assemble.sh`，也可在命令末尾传入已下载的 Qwen3 0.6B Q4_K_M 文件的绝对路径。脚本会核对分卷合并后的 SHA-256、模型摘要、两份 APK 的 SHA-256 和签名证书。通过验证的 APK 位于 `Xinyu/release/out/`。
