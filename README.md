# 墨砚 · Moyan

一款为 Android 手机、折叠屏和平板设计的离线书画应用。选一页古帖，蘸墨临写，再轻点「净稿」藏起范字，看看自己的笔画和章法。

**[下载 1.1.0 正式版 APK](https://github.com/RyanGo-lab/Moyan/releases/download/v1.1.0/Ink-1.1.0-Release.apk)**　·　[版本说明与校验值](https://github.com/RyanGo-lab/Moyan/releases/tag/v1.1.0)　·　[素材与许可](docs/ASSET_LICENSES.md)

![红纸上的流金点、横、竖钩与捺，使用应用的笔迹着色器渲染](docs/product/gold110.png)

## 灵感与致谢

墨砚的灵感来自 X 上的博主 [CatsJuice（@cats_juice）](https://x.com/cats_juice) 分享的《翰墨》。从书案上笔墨纸砚的摆放，到蘸墨、涮笔、临帖和落印的体验，《翰墨》一直是我最主要的参考。我的版本在书写手感和细节上还有差距。感谢 CatsJuice 的创作，也推荐大家去看看原作。

按我体验时的情况，《翰墨》可以免费使用部分功能，完整功能通过应用内购买解锁。具体以原作当前说明为准。墨砚是独立开发的非官方 Android 项目。

## 选一张想写的帖

| 精选 | 诗词 | 碑帖与书迹 |
|:---:|:---:|:---:|
| ![精选瀑布流](docs/product/featured.png) | ![按篇选诗](docs/product/poems.png) | ![碑帖影印与局部临摹](docs/product/rubbings.png) |

- **从一笔开始**　先练点、横、撇、捺，或用「自选文字」输入姓名、短句和整段文字，调整书体、格线与范字深浅。
- **从原帖读字**　内置 [1,222 条练习素材](docs/m3/catalog.tsv)，涵盖古诗文、成语、摘句与图版。可以从碑帖中选字，也能导入自己的图片或字体。
- **从临到写**　双指缩放、移动纸张，长按「擦」锁纸。临完一遍，切换净稿或分屏对照，检查字的重心和留白。

## 一张书案，两种手感

| 选笔 | 国色和彩毫 | 朱丝笺成品示例 |
|:---:|:---:|:---:|
| ![毛笔笔架](docs/product/rack.png) | ![国色与双色彩毫](docs/product/album-inks.png) | ![永字与朱印](docs/product/atelier-paper-1.png) |

**笔宽和墨量可以分开调。** 关闭「拟真笔锋」，毛笔保持选定宽度。开启后，提按、行笔与转折会改变笔形。自然书写保持墨色，真实毛笔随书写渐淡，蘸墨后恢复。也可以换成钢笔、中性笔或铅笔。

**墨与水各有用法。** 蘸水可以稀释笔中余墨，墨尽后只蘸水无法补满。进阶模式提供双色彩毫、流金和可收藏的自调墨色。轻蘸、来回涮洗、碰到器沿有不同的声音，纸笔声可独立调节。

<details>
<summary>看六套墨碟与笔洗</summary>

![素雪、建盏天青、松烟、竹影、暖砂、暮蓝](docs/product/ware-round.png)

</details>

**笔写、手操作。** 自动识别手写笔后，手掌触纸不会给橡皮续时。在「文房 → 设置」里把侧键设为单按擦除或单按撤回。点击擦除后，一秒没有有效擦动就恢复书写。压感、侧键及悬空时的触摸支持取决于设备与系统。

## 收笔之后

- 在「我的作品」区分草稿与完稿。封笔保留原作，继续练习可另存副本。误删可在回收站找回。
- 逐笔回放成稿，调整播放速度。回放根据最终笔迹整理顺序，省去停顿与擦改过程。
- 自定义署名、印文、书体和印式。分享时优先在原纸留白处落印，两角都拥挤才预留空间。
- 导出 PNG、透明笔迹或无声 MP4。可通过系统分享或微信发送成品，收件人与发送由你确认。

## 安装与隐私

Android 10 及以上，需要 OpenGL ES 3.0。下载上方 APK 即可安装。升级时保留旧应用直接覆盖，避免丢失本地作品。

应用不申请联网权限，无需账号。作品保存在本机，不提供云同步。卸载或清除数据前，请先导出要保留的作品。

## 从源码构建

工程使用 Kotlin、Jetpack Compose 和 OpenGL ES。准备 JDK 17、Android SDK Platform 35，设置 `JAVA_HOME` 与 `ANDROID_HOME`。首次构建需要联网下载 Gradle 和依赖。

```sh
./gradlew assembleDebug
./gradlew testReleaseUnitTest
```

Windows 使用 `.\gradlew.bat`。开发包名为 `studio.mojing.ink.dev`，可与正式版共存。未设置 `INK_KEYS` 时，`assembleRelease` 生成未签名包。官方签名私钥不随源码分发。

## 许可

本项目自有代码使用 [MIT 许可](LICENSE)。字体、字典、古籍文本、博物馆图版和第三方组件保留各自许可，详见[素材清单](docs/ASSET_LICENSES.md)与[图版来源](docs/m3/images.tsv)。
