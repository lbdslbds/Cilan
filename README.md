# 词澜 · Cilan

面向 Android 16（API 36）及以上系统的轻量英汉词典。输入英文、中文或短语查词，从阅读器分享文字，或切到翻译页处理整句。

[下载安装包](https://github.com/lbdslbds/Cilan/releases/latest) · [云端编译与设备测试](https://github.com/lbdslbds/Cilan/actions/workflows/android.yml)

<p>
  <img src="docs/home.png" alt="首页和专题词库" width="30%">
  <img src="docs/word.png" alt="深色模式的词条、双音标与例句" width="30%">
  <img src="docs/translate.png" alt="中英文互译" width="30%">
</p>

## 怎么用

- 在「查词」输入 `protein` 或「蛋白质」。词条里的英式、美式发音可以分别点按。可在设置里选择默认口音和 0.5 到 1.5 倍语速。
- 输入 `protien` 后提交，点击 `protein` 纠错。即便原拼法也是一个生僻词，仍能查看原词义。纠错候选基于本地常用词表。
- 首页的学术论文、生物医药、信息技术专题收录精选术语。全部词库还包含 ECDICT 标注的医学和计算机词义。专业解释仅供语言学习。
- 点书签收藏词条。查词历史可关闭，也可在历史页单独清空。词条页提供牛津和柯林斯官网入口，按需在外部浏览器打开，具体内容以各网站为准。
- 在支持文字选择的应用中选中内容，选择「词澜」或使用系统分享菜单。接收的文本不会自动发到网络。
- 「翻译」自动判断方向，也可以点击双箭头交换语言。原文和译文均可朗读。每次最多输入 3,000 个字符，长文分段翻译。

## 内存与系统适配

使用 Kotlin 和 Android 原生 View。APK 里的词典按每页 64 条独立压缩。先二分检索小目录，再用 `pread` 读取命中的数据页。英汉和汉英分别保留最近一页，拼写检查顺序扫描词频表，复用三行编辑距离缓冲区。没有常驻服务、开机任务、剪贴板监听或内置浏览器。系统语音按需绑定，闲置 15 秒或离开应用后释放。

- `minSdk`、`targetSdk` 和 `compileSdk` 均为 36，不限制设备的最高 Android 版本。
- 使用 Android 16 的 [系统返回观察器](https://developer.android.com/reference/android/window/OnBackInvokedDispatcher#PRIORITY_SYSTEM_NAVIGATION_OBSERVER) 在退出时停止播放和翻译。内部页面支持预测性返回的滑动预览及取消。
- 支持 [Android 16 包络触感](https://developer.android.com/reference/android/os/VibrationEffect.BasicEnvelopeBuilder) 的设备在收藏、纠错时可使用平滑触感，其他设备调用系统确认触感。
- 全面屏布局跟随系统栏、键盘和挖孔安全区调整。窗口达到 720 dp 时，首页、词条和翻译采用双栏布局，支持横屏、深色和分屏。

## 隐私和限制

查词、纠错、生词本无需网络。整句翻译记录不写入词典数据库。联网翻译需同意发送原文，每次由用户点击发起，请勿发送未公开论文、个人信息或其他敏感文本。可在设置撤回授权。本机翻译调用 Android 系统的 [TranslationManager](https://developer.android.com/reference/android/view/translation/TranslationManager)，需要厂商提供对应服务与语言包，失败时不会自动上传。

遇到联网额度不足或缺少本机语言包时，可手动点「用其他应用翻译」把原文交给系统支持的翻译应用。没有可用应用时，可选择复制原文并打开必应翻译网页，手动粘贴。

语音使用已安装的离线引擎。若系统缺少指定口音，请安装对应语音包或选择其他引擎。录音、存储、通讯录等权限均不需要。系统语音是合成发音，可能无法正确处理缩写、专有名词和多音词。

## 数据

- [ECDICT](https://github.com/skywind3000/ECDICT) 提供英汉释义和词形。仓库许可见 [ECDICT.LICENSE](lexicon/ECDICT.LICENSE)。
- [ipa-dict](https://github.com/open-dict-data/ipa-dict) 提供英、美音标。仓库许可见 [IPA.LICENSE](lexicon/IPA.LICENSE)。
- [专题词汇与例句](lexicon/terms.txt) 随应用编译。精选词条采用便于学习的宽式音标。部分术语的发音参考了剑桥的 [cytokine](https://dictionary.cambridge.org/pronunciation/english/cytokine)、[mitochondrion](https://dictionary.cambridge.org/pronunciation/english/mitochondrion) 和 [asynchronous](https://dictionary.cambridge.org/pronunciation/english/asynchronous) 词条。
- 联网翻译使用 [MyMemory](https://mymemory.translated.net/doc/spec.php)。[使用限制](https://mymemory.translated.net/doc/usagelimits.php)及[隐私条款](https://mymemory.translated.net/terms-and-conditions)适用。

## 构建

使用 JDK 17、Android SDK 36、Python 3.11 或更高版本及 curl，运行 `./gradlew testDebugUnitTest assembleRelease`。Windows 可用 `gradlew.bat`。
首次构建将下载并校验上游词库。也可以预先将与 [tools/pack.py](tools/pack.py) 校验值匹配的 ecdict.csv、en_UK.txt、en_US.txt 放在 work/data/。

GitHub Actions 在 Ubuntu 上编译并压缩发布版，验证 APK 的系统版本要求，在 API 36 模拟器执行 [设备测试](tools/smoke.py)。构建产物中的 `Cilan-test.apk` 仅供 CI 测试，临时签名每次变化。日常安装请选择 Releases 中使用固定证书签名的安装包。

推送到 main 时，若提交说明包含 `[translation-check]`，模拟器还会使用固定公开例句测试联网翻译和方向切换。默认测试不访问翻译服务。

维护者可在 Windows PowerShell 7 中用 [本地签名脚本](tools/sign.ps1) 为 `Cilan-unsigned.apk` 签名。首次使用 `-CreateKey`，更新时复用相同密钥。签名目录 `.signing/` 不参与提交，口令由当前 Windows 用户的 DPAPI 保护。请单独安全备份密钥和可恢复的口令。

### 如何复核内存

下载工作流的 Android16-report，查看截图和 Android 系统的原始内存报告。真机安装后也可在各个使用场景运行 `adb shell dumpsys meminfo io.github.lbdslbds.cilan`。关注 TOTAL PSS，单位为 KiB。目标约为 50 MiB。采样值仅代表当前设备和测试时刻，不包含单独进程的输入法、系统翻译引擎或语音引擎。
