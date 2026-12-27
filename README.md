# 词澜 · Cilan

Android 16 及以上的轻量 Collins API 查词客户端。界面使用原生 Android Views，直接读取系统莫奈色板，支持深浅主题、横屏分栏、边到边布局和 Android 16 系统返回手势观察。

## 安装与使用

1. 在 [GitHub Releases](https://github.com/lbdslbds/Cilan/releases/latest) 下载并安装带版本号的正式 APK。
2. 在 [Collins 官方页面](https://blog.collinsdictionary.com/collins-api-apply-for-a-key/) 申请个人可用的 API 密钥，确认所需词典的授权。首次打开时粘贴密钥，点「连接词典」。
3. 点击词典名称选择 Collins 返回的词典，输入单词或短语并点查询。可以从其他应用选中文本后分享给词澜，确认后才会发送。
4. 音标、释义、例句和发音以所选词典及具体词条为准。若有多种口音，点对应按钮播放。右上角钥匙图标可切换或移除密钥。

本应用是独立客户端。使用前请确认 [Collins 授权条款](https://blog.collinsdictionary.com/terms-conditions-collins-api/) 和个人额度。应用只访问 [Collins API](https://api.collinsdictionary.com/api/v1/documentation/html)，需要联网和有效密钥。应用不提供随包密钥，也不在本机建立词条库。请勿在仓库、Issues 或日志中提交密钥。

## 隐私与资源

- 密钥使用 Android Keystore 管理的 AES-GCM 密钥加密，保存在应用私有目录。应用不备份数据。请求通过 HTTPS 发送，密钥只放在 API 请求头。
- 仅保存连接信息和当前词典代码。查询词与词条保留在当前界面，不保存查询历史，不缓存词条或音频。升级后不读取旧版个人数据。
- 播放时只接受来自 api.collinsdictionary.com 的 HTTPS MP3 链接。播放请求不附带密钥。应用只声明网络权限。
- 不读取壁纸文件。颜色由系统提供，效果取决于系统当前的壁纸配色或基础色设置。
- 进程 PSS 告警和系统常驻内存软预算共用 `gradle.properties` 中的 `cilan.memoryBudgetMiB=25`。任一发行包或基准测试包的进程 PSS 采样超过 25 MiB 时，GitHub Actions 会列出对应场景并发出警告。调试包的读数单独报告。
- 发行版使用 AGP 9 的 R8 代码与资源联合优化。词条在工作线程上处理，显示时只保留排版后的正文和必要的词条信息，旋转屏幕时复用正文。
- Android 17 QPR2（API 37.2）起，发行包和基准测试包声明 [25 MiB 常驻内存软预算](https://developer.android.com/topic/performance/memory/app-memory-budgets)。若系统未启用清单预算，应用首次启动时通过系统 API 请求同一预算。CI 核对两份 APK 的声明，并在 Android 17 QPR2 上记录应用与进程两级预算，检查单进程应用的有效值。
- 软预算按内存控制组统计，和 PSS 口径不同，实际内存可能超过目标。Android 16 保留应用内优化和云测 PSS 告警，系统会忽略软预算声明。

## 构建与测试

使用 Temurin JDK 27、Gradle Wrapper 9.9.4、Android Gradle Plugin 9.5.3 和 Kotlin 2.5.0。AGP 提供内置 Kotlin 支持，根构建脚本选择编译器版本。应用的 Java 字节码目标保持为 17。

安装 Android SDK Platform 37.2 和 Build Tools 37.0.0。最低系统版本为 Android 16（API 36），目标版本为 Android 17（API 37）。

```sh
./gradlew testDebugUnitTest assembleRelease assembleBenchmark assembleDebug assembleDebugAndroidTest
```

[GitHub Actions](https://github.com/lbdslbds/Cilan/actions/workflows/android.yml) 在 main 分支更新和拉取请求时编译。CI 检查实际解析的插件版本、系统要求、打包内容和签名，同一批产物在 Android 16 与 17 模拟器上分别测试。每份设备报告都包含截图、进程 PSS 和原始采样结果。

- 发行包通过临时签名安装，测试首次配置、文本分享、深色模式、横屏及后台服务。
- 独立的 benchmark 包使用发行版的 R8 优化设置和内存预算，不声明联网权限。ADB 在进程外测量查词页、同进程内连续 8 次查询（含一条 48 个义项的长词条）、闲置、后台及恢复后的内存。支持预算上报的系统还会生成预算记录。模拟数据只用于测试。
- 调试包通过 Android Instrumentation 验证密钥加密、查词、排版及发音按钮。该进程包含测试工具开销。

这些数据是模拟器上的采样值。测试没有使用授权密钥，未覆盖在线词条请求、真实音频播放或真机内存峰值。正式版使用本地证书签名。

词典内容归出版方所有。www.collinsdictionary.com © HarperCollins Publishers Ltd 2025
