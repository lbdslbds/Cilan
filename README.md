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
- 以约 50 MiB 进程 PSS 为优化目标。使用单个可回收后台线程和有上限的响应缓冲区，无常驻服务。实际占用会随系统、屏幕、词条和音频变化。

## 构建与测试

使用 JDK 17、Android SDK 36、Build Tools 36.0.0 和仓库中的 Gradle Wrapper。

```sh
./gradlew testDebugUnitTest assembleRelease assembleDebug assembleDebugAndroidTest
```

[GitHub Actions](https://github.com/lbdslbds/Cilan/actions/workflows/android.yml) 在 main 分支更新和拉取请求时编译。CI 检查系统版本、打包内容和签名，在 API 36 模拟器上测试发行包的配置页、文本分享、深色模式、横屏和 PSS。

独立测试包通过 Android Instrumentation 注入手写的模拟响应，验证加密、查词、内容排版及发音按钮。测试不使用有效密钥，不验证线上授权或实际录音播放。模拟数据不会进入发行版。云端测试签名仅用于验证，正式版使用本地证书签名。

词典内容归出版方所有。www.collinsdictionary.com © HarperCollins Publishers Ltd 2025
