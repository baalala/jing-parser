# 鲸解析（jing）

包名 `com.mingyue.jing`，v1.2。安卓上贴一条抖音链接，把里面的媒体解析出来下载，顺带能把视频的音轨单独抽出来转成 MP3。纯原生、除了一个 jump3r 之外零第三方库、没有 gradle，`bash build.sh` 编到底，产物 220KB 左右。

## 一个坑值得单说：MP3 编码

安卓上没有 `javax.sound.sampled`，而纯 Java 的 LAME 要靠它。所以：

- `src/javax/sound/sampled/AudioFormat.java` 是个**最小壳**，只实现 `LameEncoder` 用到的那几个方法，别当正经音频库看。
- `Mp3Lame.java` 直接用 jump3r 自带的 `de.sciss.jump3r.lowlevel.LameEncoder`。自己照 `Lame` / `LameGlobalFlags` 那套接出来的流是坏的——能生成文件，解出来一片静音，这个坑本鲸踩过。
- `Audio.java` 负责 `MediaExtractor` 拆音轨 → PCM → 128kbps MP3。

## 结构

| 文件 | 作用 |
| --- | --- |
| `MainActivity.java` | 读剪贴板自动解析，多次拿不到结果就把输入框亮出来手填 |
| `Douyin.java` | 抖音四条路子：分享页 / 详情接口 / 第三方接口 / 主站 SSR，挨个兜底 |
| `Net.java` | 手写 HTTP，带简易 cookie 罐（同域自动回带），直连上游、不走代理 |
| `Audio.java` / `Mp3Lame.java` | 抽音轨、转 MP3 |
| `Codec.java` | 看视频实际是什么编码，决定要不要换条流 |
| `Item.java` / `Result.java` / `Task.java` | 一条待下载媒体、一次解析结果、后台执行回主线程 |
| `Saver.java` / `Paths.java` | 一律存到系统「下载」目录，文件名从分享链接里截干净的 |
| `Prefs.java` | 只存两样：抖音 cookie、上次输入 |
| `Ui.java` | 白底大字、按钮够大的手搭控件 |

## 第三方依赖

`vendor/jump3r.jar` 是 jump3r 1.0.5（`de.sciss`，上游 <https://git.iem.at/sciss/jump3r>），用来做纯 Java 的 LAME 编码，这份原样存在仓库里（353,082 字节，SHA-256 `89a5894eee514f9e86a61f01d59b2665af6eddcc25b01accc86514bae16f0054`）。许可条款以上游为准，本仓库没去改它。

`build.sh` 会拿它在 `libs/` 下现造一个去掉 `META-INF` 的安卓版本 `libs/jump3r-android.jar`，那是构建产物、写在 .gitignore 里，不用提交。

## 编译

```sh
export JING_TC=/workspace/源码/toolchain     # android-13.jar / d8.jar / keystore.jks
export JING_KS_PASS=你的keystore口令          # 或写进 $JING_TC/keystore.pass
bash build.sh                               # 产物 $JING_OUT，默认 成品/鲸解析.apk
```

minSdk 23，targetSdk 33。抖音 cookie 只在运行时存进 SharedPreferences 和内存 cookie 罐，仓库里没有任何账号信息。

## 说明

仅供个人学习和研究，抖音接口与风控随时可能变，解析失败优先看返回内容；请尊重内容版权。
