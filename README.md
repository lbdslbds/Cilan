# 词澜 · Cilan

Android 16（API 36）及以上的轻量中英词典。项目以 Kotlin 和系统原生视图开发，支持离线查词、拼写纠错和双向翻译。

## 数据

- [ECDICT](https://github.com/skywind3000/ECDICT) 提供英汉释义和词形。仓库许可见 [ECDICT.LICENSE](lexicon/ECDICT.LICENSE)。
- [ipa-dict](https://github.com/open-dict-data/ipa-dict) 提供英、美音标。仓库许可见 [IPA.LICENSE](lexicon/IPA.LICENSE)。
- [专题词汇与例句](lexicon/terms.txt) 随应用编译。
- 联网翻译使用 [MyMemory](https://mymemory.translated.net/doc/spec.php)。[使用限制](https://mymemory.translated.net/doc/usagelimits.php)及[隐私条款](https://mymemory.translated.net/terms-and-conditions)适用。

## 构建

使用 JDK 17、Android SDK 36、Python 3.11 或更高版本及 curl，运行 `./gradlew testDebugUnitTest`。Windows 可用 `gradlew.bat`。
首次构建将下载并校验上游词库。也可以预先将与 [tools/pack.py](tools/pack.py) 校验值匹配的 ecdict.csv、en_UK.txt、en_US.txt 放在 work/data/。
