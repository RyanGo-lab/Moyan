# 内置素材与许可

[1.0.2 新增字体清单、来源与校验值](FONTS_1.0.2.md)。该清单为历史记录。1.0.9 移出六份字体文件，保留许可文本供追溯。新笔图、彩墨和纸纹均由本工程代码绘制，未打包参考视频或截图。

## 1.1.2 文房入口

文房字标由工程的 PortalProofTest 以马善政楷书和 EBAS 印文绘制，随包仅保存小幅透明字标。

## 1.1.1 款印

印文使用[全字庫說文解字 EBAS](https://font.doany.cn/f/ebas) 与原有霞鹜篆书。EBAS 源自[全字庫 CNS11643](https://www.cns11643.gov.tw/)，依[政府資料開放授權條款第 1 版](https://data.gov.tw/license)使用，随包附有 [EBAS-NOTICE.txt](../app/src/main/assets/EBAS-NOTICE.txt)。原字型文件保持不变，程序在绘制时按印面调整字形宽窄、粗细及位置。方篆和圆篆为印面风格。简繁索引只用于找字，不改动保存的印文。

## 第二轮影印底图

|应用内名称|原作与数字来源|使用方式|
|---|---|---|
|兰亭序 · 神龙本|王羲之原文，唐人摹本，传冯承素摹。[Wikimedia Commons 文件说明](https://commons.wikimedia.org/wiki/File:LantingXu_Shenglongben.jpg)|按来源页的公有领域标记使用平面复制图，保留原文件 lanting.jpg，3629 × 1190。卷面本身为摹本。|
|曹全碑 · 拓本|东汉碑刻，公元 185 年。[Wikimedia Commons 文件说明](https://commons.wikimedia.org/wiki/File:%E6%9B%B9%E5%85%A8%E7%A2%91.jpg)|按来源页的公有领域标记使用拓片影像，保留原文件 cao.jpg，1348 × 2824。|

上表区分了古代作品与具体数字文件，许可判断限于列出的文件。未采用带有现代校注、出版编排或额外商业授权要求的碑帖集。第三轮补录的碑帖、影印范围见下表。用户自行导入的素材保存在本机，不会被回传或进入应用分发包。

## 第二轮字体与练习

- [霞鹜篆书](https://github.com/lxgw/LxgwSeal) 使用未改动的 LXGWSeal-Regular.ttf。应用内附 LXGWSeal-OFL.txt，包含 LXGW、Klee 和 Batang/Gungsuh 著作权说明及 SIL Open Font License 1.1。
- [马善政](https://github.com/google/fonts/tree/main/ofl/mashanzheng) 与 [志莽行书](https://github.com/google/fonts/tree/main/ofl/zhimangxing) 沿用首版文件，OFL 原文分别位于 mashanzheng-OFL.txt、zhimangxing-OFL.txt。上述文件均在 app/src/main/assets。
- 26 项离线练习分 17 类，其中影印 2 项，其余 24 项为排印、空格和个性化练习。《兰亭集序》起始练习及作品墙文字为排印。影印入口标为「影印」。古诗文、三字经、千字文使用古代原文节选，排版由程序生成。
- 画谱 21 项，Studies.kt 绘制 20 项，另复用首版程序绘制的墨竹。7 项花鸟山水、10 项童趣、4 项素描。见 [画谱总览](m2/studies.png)。
- 首版纸纹、笔杆、笔毛、装饰、拟音与字体的来源详见 [首版资源清单](ASSETS.md)。用户视频仅用于观察交互，未打入 APK 或源码压缩包。

## 第三轮新增资源

[逐件图像许可与文件摘要](m3/images.tsv) 包含 91 张新增图版的文件名、作者归属、作品名、来源、链接和 SHA-256。第三轮共新增中国书迹 36 张、东亚书迹 6 张和绘画 49 张。另沿用上述两幅原图。[定位表](m3/glyphs.tsv) 的坐标与 [目录](m3/catalog.tsv) 通过资源名关联，可查到每个定位的作品、版别和来源。手工标注的局部只在运行时裁取。对摹本、传作及拓本按其来源标示，不对作者真伪作新的鉴定。

- 21 张新增 Wikimedia Commons 文件采用对应文件页标明的 Public domain 依据。编号中 plateu 为原文件，plater 为来源站给出的 1280 像素宽版本。示例见 [玄秘塔碑](https://commons.wikimedia.org/wiki/File:唐_柳公权_玄秘塔碑整拓.jpg)、[苦笋帖](https://commons.wikimedia.org/wiki/File:怀素_苦笋帖.jpg)、[苏轼寒食帖局部](https://commons.wikimedia.org/wiki/File:Su_shi-calligraphy.jpg)。仅限清单所列图像。
- 其余 70 张取自 [Cleveland Museum of Art Open Access](https://www.clevelandart.org/open-access) 的开放藏品。逐件核对馆方记录的 share_license_status 为 CC0，来源列含藏品号。按馆方版本和图像区分单幅与册页。图片主要用于临习，未将博物馆标志作为应用素材。
- [chinese-poetry](https://github.com/chinese-poetry/chinese-poetry) 的唐诗、宋词、诗经、论语和 [蒙学](https://github.com/chinese-poetry/chinese-poetry/tree/master/蒙学) 等古代作品电子文本按仓库 MIT 条款使用。保留 JackeyGao 的声明于 poetry-LICENSE.txt。部分篇目用通行本文字或学习节选，目录注明。成语取常用词及 [chinese-xinhua](https://github.com/pwxcoo/chinese-xinhua) 词条，MIT 声明见 words-LICENSE.txt。仅收词形，不附词典释义。一级字表以 [通用规范汉字表转录](https://github.com/shengdoushi/common-standard-chinese-characters-table) 的 2013 年一级规范字顺序为基础，仅用规范字符序列。
- 简繁字符字典来自 [OpenCC](https://github.com/BYVoid/OpenCC)，随应用保留 STCharacters.txt、TSCharacters.txt、OpenCC-LICENSE.txt。编库时做简繁转换，规范字表简体保留原字。运行时只做单字对应和查找。
- serif.otf 为 [Noto Serif CJK SC](https://github.com/notofonts/noto-cjk/tree/main/Serif) 的简繁正文补字子集。保留 SIL Open Font License 1.1 和版权信息于 serif-OFL.txt。各字体旁的 .chars 来自实际 cmap。马善政、志莽、霞鹜篆书和宋体均作为现代字体使用。
- Studies.kt 新增自绘矢量路径《溪虾》《林间幼鹿》。应用未接入商用碑帖字库。所有许可文本位于 app/src/main/assets。用户的字帖、字体与作品不纳入产品资源。
