# 哔哩音乐（BiliMusicPlayer）

把**哔哩哔哩公开视频合集**当成音乐播放器来听的 Android App。

首页 / 我的页真机截图：`docs/screenshot-home.png`、`docs/screenshot-mine.png`。

Kotlin + Jetpack Compose + ijkplayer，暗色二次元夜景 + 毛玻璃 UI、悬浮 Tab、底部迷你播放器；
支持音频 / MV 切换、Hi-Res 无损、杜比全景声、B 站字幕歌词、歌单、我喜欢的、播放列表；
通知栏 / 锁屏 / **vivo 原子播放器**通过标准 `MediaSession` 同步信息与控制。

---

## 1. 功能

| 模块 | 说明 |
| --- | --- |
| 首页 | 推荐歌单（音乐区排行榜里的合集自动聚合）、最近播放、热门 MV |
| 搜索 | B 站视频搜索（WBI 签名），点结果直接播放；多 P 视频自动展开为分 P 歌单 |
| 导入合集 | 粘贴「合集 / 系列 / 收藏夹 / 视频页」链接，保存为本地歌单 |
| 播放页 | 毛玻璃封面、进度拖动、上一首/下一首、歌词滚动、播放列表、收藏 |
| 音频 / MV | 一键切换，切换时保持播放进度 |
| 音质 | 自动 / Hi-Res 无损 / 杜比全景声 / 192K / 132K / 64K |
| 歌词 | 优先 B 站字幕；没有字幕时自动用方块电台（QQ 音乐库）按歌名匹配歌词，逐行高亮滚动；也可手动导入 LRC |
| MV 全屏 | 播放页视频右上角全屏按钮：横屏 + 隐藏系统栏，返回键/退出按钮恢复；**同一个 SurfaceView 只改布局，不重建 surface**，避免全屏后黑屏 |
| 我的 | 我喜欢的、自建歌单、已导入合集、设置（Cookie / 音质 / 播放模式） |
| 后台 | ijkplayer + `MediaSessionCompat`，通知栏、锁屏、vivo 原子播放器均可控制 |
| 登录 | B 站 App **扫码登录**（passport 二维码接口 + ZXing），登录后自动拉取头像/昵称/UID/等级/大会员并在「我的」页展示 |
| 解码 | ijkplayer 硬解优先，失败自动回退软解；设置里可强制硬解/软解 |
| 封面补全 | 可选封面来源：默认 B 站封面 / 强制方块电台（QQ 音乐库按歌名匹配，串行 + 分批 + 缓存） |
| 主题 | 4 套主题：夜紫 / 深海 / 樱夜 / 暗夜，背景渐变与强调色联动 |
| 背景 | 主题渐变 / 本地图片（仅存应用私有目录）/ 每日 Bing / 随机二次元（t.alcy.cc），模糊 0–60dp、暗化 0–80% 可调 |
| 一言 | 首页展示一言，点击换一句，失败时显示上一条缓存 |
| 搜索历史 | 本地保存最近 30 条，可单条删除、一键清空 |
| AI 自动纠错 | 封面/歌词匹配失败时，把 B 站标题交给 OpenAI 兼容端点清洗成歌名再重试；每轮最多 3 次 AI 调用，结果按 bvid 缓存 |
| 悬浮窗歌词 | 在其他应用上显示当前歌词两行，可拖动、点击回到 App；播放曲目变化自动换词，无需打开播放页 |
| 本地存储 | SQLite（收藏、歌单、合集、历史），无 Room / 无注解处理器 |

## 2. 技术栈

- Kotlin 2.2.10 / AGP 8.12.0 / Gradle 8.14.3 / JDK 17+
- Jetpack Compose（Material 3）+ 自绘毛玻璃卡片 / 夜空背景
- 标题字体：ZCOOL KuaiLe（站酷快乐体，OFL 开源）
- **ijkplayer 0.0.16**（B 站开源播放内核，`io.github.blankyn` 的 Android 构建：libijkplayer / libijksdl / libijkffmpeg）+ MediaSessionCompat 通知
- OkHttp + Gson（手写 JSON 解析，接口字段容错）
- ZXing core（扫码登录二维码渲染）
- 原生 SQLiteOpenHelper
- minSdk 26 / targetSdk 36，仅 arm64-v8a / armeabi-v7a

## 3. UI 设计实现

| 规范 | 实现 |
| --- | --- |
| 暗色二次元夜景 | `AnimeNightBackground`：深紫 `#352058` → 深蓝 `#0D1124` 径向渐变，叠加星点与两处紫/冰蓝光晕 |
| 远处角色剪影 | 自绘 `bg_silhouette` 矢量，双层 `alpha 0.14 / 0.07` + `blur 30/42dp` |
| 毛玻璃卡片 | 24dp 圆角；`#1A1A24` 42% 叠色；0.5dp 白边（22%→5% 渐变）；左上冰蓝 `#81D4FA` 折射光晕；4% 噪点贴图；24dp 柔和投影 |
| 卡片比例 | 歌单卡片 16:9，封面做 6dp 柔化后叠玻璃层 |
| 标题 | ZCOOL KuaiLe 手写感字体，主色紫 `#B388FF`，字号偏大 |
| 正文 | `#E0E0E8`，字号小一号，行高放宽（24/21sp） |
| 留白 | 卡片内 `horizontal 20dp / vertical 16dp` |
| 例外约束 | 不用纯黑背景、不用无模糊的半透明白、不用粗描边 |

## 3. 目录结构

```
BiliMusicPlayer/
├── app/src/main/java/com/bilimusic/player/
│   ├── App.kt                     # Application + 简易 ServiceLocator
│   ├── MainActivity.kt            # 入口、通知权限、播放服务连接
│   ├── net/
│   │   ├── Wbi.kt                 # WBI 签名（mixin key 重排 + MD5）
│   │   ├── BiliClient.kt          # B 站接口 + 扫码登录 + 字段解析
│   │   └── MuYunClient.kt         # 方块电台 /api/*（限速 + 批量详情）
│   ├── model/Models.kt            # Track / SongList / 音视频流 / 歌词
│   ├── data/
│   │   ├── Settings.kt            # Cookie / 音质 / 播放模式
│   │   ├── LocalDb.kt             # 收藏、歌单、合集、历史
│   │   └── BiliRepository.kt      # 业务聚合、链接解析、音质挑选
│   ├── player/
│   │   ├── IjkEngine.kt           # ijkplayer 内核（硬解优先、失败自动软解）
│   │   ├── PlaybackService.kt     # 前台服务 + MediaSessionCompat + 通知
│   │   └── PlayerController.kt    # 队列 + 状态流 + 切歌/换音质
│   └── ui/                        # Compose UI
│       ├── AppRoot.kt / AppViewModel.kt
│       ├── Glass.kt / FloatingTabBar.kt / MiniPlayer.kt / TrackRow.kt
│       └── screens/               # Home / Search / Library / Collection / Player / Settings
├── tools/verify-api.ps1           # 命令行验证 WBI 与各接口是否可用
└── docs/                          # 真机截图
```

## 4. 构建

环境：JDK 21、Android SDK（compileSdk 36）、Gradle 8.14.3。

```bash
./gradlew assembleDebug        # Windows: gradlew.bat assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

> 工程路径含中文时，`gradle.properties` 已加 `android.overridePathCheck=true`；
> 若 aapt2 仍报错，可把工程放到纯英文路径再构建。

安装：

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

## 5. 使用说明

### 5.1 导入合集

在「我的 → 导入合集」粘贴链接，支持的格式：

```
https://space.bilibili.com/{mid}/channel/collectiondetail?sid={sid}   合集
https://space.bilibili.com/{mid}/channel/seriesdetail?sid={sid}       系列
https://space.bilibili.com/{mid}/favlist?fid={fid}                    收藏夹（需 Cookie）
https://www.bilibili.com/video/BVxxxxxxxxxx                           视频（多 P 自动展开）
```

### 5.2 扫码登录（推荐，不用填 Cookie）

1. 「我的 → 设置 → 扫码登录 → 生成登录二维码」
2. 用 B 站手机客户端扫码，并在手机上确认
3. 登录成功后自动写入 `SESSDATA` 等 Cookie，Hi-Res / 杜比 / 高清 MV 立即可用

也可以在下方手动粘贴 Cookie（浏览器 F12 → Network → 任意请求的 Request Headers）。

不同账号权限对应：

| 能力 | 条件 |
| --- | --- |
| 192K / 132K / 64K 音频 | 无需登录 |
| Hi-Res 无损（30251）、杜比全景声（30250） | 大会员 + Cookie |
| MV 1080P / 1080P+ | 登录（+ 大会员） |
| 收藏夹导入 | Cookie |

### 5.3 vivo 原子播放器

App 使用标准 `MediaSessionService` + `MediaStyle` 通知，并写入标题、作者、封面 URI、时长。
vivo（OriginOS）的原子播放器 / 原子通知会读取该 MediaSession；在系统设置里允许「哔哩音乐」的通知与后台运行即可在原子播放器中显示与切歌。

### 5.4 歌词

播放页会优先读取该视频的 B 站字幕；没有字幕时显示「暂无歌词」。
点播放页歌词栏右侧「导入 / 替换 LRC」，粘贴 LRC 文本或纯文本歌词即可，按视频（bvid）保存在本地，下次自动加载。

```lrc
[00:12.34]第一句歌词
[00:18.50]第二句歌词
```

### 5.5 主题 / 背景 / 一言

- **设置 → 主题**：夜紫 / 深海 / 樱夜 / 暗夜，背景渐变与强调色一起切换。
- **设置 → 背景**：主题渐变、本地图片、每日 Bing、随机二次元；模糊 0–60dp、暗化 0–80% 实时预览；Bing 每天自动更新，随机壁纸点「换一张」。
- 本地图片通过系统图片选择器导入，只复制到应用私有目录，不上传。
- 首页标题下的**一言**卡片点击可换一句，失败时显示上一条缓存。
- 空白搜索页会展示**搜索历史**，支持单条删除与清空。

### 5.6 AI 自动纠错（OpenAI 兼容）

- 设置 → **AI 自动纠错**：Base URL 默认 `https://ai.zicyun.cn/v1`、模型 `gpt-5.6-sol`；
  `x-openai-actor-authorization: local-image-extension` 等请求头**已内置**，用户只需填网关地址、模型和 API Key（Key 只存本机）。
- 当方块电台按标题匹配不到封面/歌词时，把标题 + 上传者发给 AI，让 AI 提取规范歌名后重试；
  每轮最多 3 次 AI 调用，结果按 bvid 缓存（`ai_titles`）。
- 「测试连接」可直接验证 Key、Base URL、模型和 Header。
- AI 返回空标题或无效 JSON 时不会强行替换，避免把错误封面套上去。

### 5.7 悬浮窗歌词

- 设置 → 封面与歌词 → 打开「悬浮窗歌词」，首次会跳转系统「显示在其他应用上层」授权。
- QQ 音乐风格：当前行主题色加粗、下一行弱化、底部细进度条；气泡可拖动并记住位置。
- 回到 App 自动隐藏，切到桌面/其他 App 自动显示；点气泡回到 App，通知栏可关闭。
- 歌词由播放状态驱动，切歌自动切换，不依赖是否打开播放页。

## 6. 使用的接口

| 用途 | 接口 |
| --- | --- |
| WBI 密钥 | `GET /x/web-interface/nav` |
| 搜索 | `GET /x/web-interface/wbi/search/type`（WBI） |
| 视频信息 / 分 P | `GET /x/web-interface/view` |
| 播放地址（DASH） | `GET /x/player/wbi/playurl?fnval=4048`（WBI） |
| MV 的 MP4 | `GET /x/player/playurl?fnval=1&qn=80` |
| 字幕（歌词） | `GET /x/player/wbi/v2` → `subtitle.subtitles[].subtitle_url` |
| 排行 | `GET /x/web-interface/ranking/v2?rid=3` |
| 热门 | `GET /x/web-interface/popular` |
| 合集列表 | `GET /x/polymer/web-space/seasons_archives_list` |
| 系列列表 | `GET /x/series/archives` |
| 收藏夹 | `GET /x/v3/fav/resource/list` |
| 扫码登录 | `GET /x/passport-login/web/qrcode/generate`、`.../qrcode/poll` |
| 封面补全 | `GET https://music.muysky.cn/api/search`、`POST /api/songs/detail`（免鉴权） |
| 每日 Bing | `GET https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=1&mkt=zh-CN` |
| 随机壁纸 | `GET https://t.alcy.cc/json?mp=N` |
| 一言 | `GET https://international.v1.hitokoto.cn/?encode=json` |
| AI 纠错 | `POST {base_url}/responses`（OpenAI Responses API，Bearer + `x-openai-actor-authorization`） |

WBI 签名算法按 [bilibili-API-collect](https://github.com/SocialSisterYi/bilibili-API-collect) 文档实现，
`tools/verify-api.ps1` 用官方测试向量验证过 `w_rid` 计算结果一致。

## 7. 真机验证记录

设备：vivo V2302A（Android 16 / API 36，arm64-v8a），USB 无线调试安装。

已验证通过：

| 项 | 证据 |
| --- | --- |
| 安装 / 启动 / 首页 | 首页拉到真实推荐歌单与热门 MV |
| ijkplayer 音频播放 | `dumpsys audio` 出现 `AudioTrack ... state:started`（44.1kHz 立体声） |
| 自动切歌 | 15 秒曲目播完后自动进入下一首并重新 prepare |
| 通知栏 | `MediaStyle` 通知含标题/作者/封面大图/上一首/暂停/下一首 |
| MediaSession | `dumpsys media_session` 中 BiliMusic 会话 `active=true`、`state=PLAYING` |
| 后台播放 | 切到其他 App 后仍持续播放，进度继续 |
| 新 UI | 紫色夜空渐变、手写体标题、24dp 毛玻璃卡片、16:9 歌单卡、悬浮 Tab + 底部遮罩，在 vivo 上渲染正常 |
| 我的页资料卡 | 未登录态显示占位头像、提示与「去登录」；登录成功后展示头像 / 昵称 / UID / Lv / 大会员 |
| 单曲点击 | 分 P 歌单里点任意一首直接播放（之前会重新展开分 P，只能靠「播放全部」） |
| 方块电台歌词 | 《自由的你》B 站无字幕 → muysky 匹配到 QQ 音乐歌词 36 行，滚动高亮正常 |
| 数据库 v4 | 修复全新安装时 `onCreate` 未建 `lyrics` / `mu_yun_cover` 表，导致歌词与封面缓存报错的问题 |
| 用户资料 | 修复 `nav` 需 `buvid3` 风控参数、以及 `vip.label` 为对象导致 `UnsupportedOperationException: JsonObject` 的问题；真机显示头像 / 昵称 / UID / Lv.5 |
| 歌曲封面 | 按歌名匹配方块电台（QQ 音乐库）封面并替换 B 站视频封面：真机一轮 `total=12 matched=3`，首页 3 首封面已替换 |
| 主题 / 背景 | 真机默认加载 Bing 每日图；切换「深海」后强调色与背景联动；模糊、暗化滑杆实时生效 |
| 随机二次元 | 修复 `mp=1` 时接口返回 `data` 对象（无 `links`）的解析；真机成功加载并显示动漫壁纸 |
| 换一张 | 每次下载生成新的时间戳文件名并给 Coil 加 cacheKey，避免同路径缓存导致“点了没反应”；真机换图成功并提示「背景已更新」 |
| 封面匹配 | 修复旧缓存空结果不重试：加入 `cover_cache_version`，升级后清空一次 `mu_yun_cover`；标题归一化支持空格拆分、中英文分隔符、引号；真机日志 `偏爱 / 阳光彩虹小白马 / 八方来财 / 剑灵2` 均命中并写缓存 |
| AI 纠错 | 真机 `ai http=200`；`阳光彩虹小白马` 经 AI 清洗后命中并替换；`给我们的组合起个名！` 清洗后仍无匹配则保持 B 站封面，不误替换 |
| 清空最近播放 | 首页「最近播放」右侧新增「清空」，真机点击后列表消失并提示「最近播放已清空」 |
| MV 切后台 | 监听 `ON_RESUME` 重新 `setDisplay` 并 `seek` 到当前进度强制重绘，修复切后台回来 MV 黑屏 |
| 分P 封面 | 封面 / AI / 歌词缓存键从 `bvid` 改为 `bvid#cid`；同一合集不同分P独立匹配，AI 逐分P纠错（真机缓存已出现 `BV1BDk2YCEHF#27419215717` 等多条） |
| 播放页封面 | 播放时优先使用已匹配封面；列表补全后通过 `syncArtworkForCurrent` 同步播放页与通知栏 artwork |
| 切歌自动播放 | 切歌 / 下一首统一 `autoPlay=true`；换曲时先 `release` 旧播放器并等待 150ms 再建新 player（避免原生 prepare 卡死）；音频焦点 transient loss 有 2.5s 保护窗 + 起播看门狗。真机切歌后 MediaSession 状态为 `PLAYING(3)`，新 player 0.5s 内 prepared |
| 音频↔MV 无缝 | `reloadCurrent` 记录切换前的播放状态与进度，切回后沿用：播放中继续播、暂停保持暂停，进度不归零 |
| 歌词切歌 | 歌词缓存/去重键从 `bvid` 改为 `bvid#cid`，切歌（含同视频不同分P）立即清空并重载；真机 `loadLyrics ... currentFor=上一个 bvid#cid` 后加载新歌词 |
| 悬浮窗歌词 | 真机授予悬浮窗权限后，桌面/其他应用上显示 QQ 音乐风歌词：当前行高亮 + 下一行 + 进度条，可拖动、点回 App；回到 App 自动隐藏 |
| 歌词高亮 | 播放页按时间戳高亮当前行（主题色 + 加粗 + 自动滚动），首行在 0s 也会高亮 |
| 首页歌单 | 推荐歌单 / 最近播放改为手动切换 chip，默认始终显示推荐歌单；最近播放只在用户点选时替换，不随页面切换自动占据 |
| 睡眠定时 | 播放页「定时」：30/60 分钟、播完当前歌暂停、取消；到点自动 pause |
| 播放手势 | 封面双击收藏、左右滑切歌、上下滑调系统音量 |
| 倍速 / 片头 | 播放页循环倍速（0.75–2.0x）；设置「跳过片头」0–30s 自动 seek |
| 预加载 | 队列解析结果缓存，切歌直接复用；起播 300ms 音量淡入 |
| MV 画中画 | 视频模式按 Home 自动进入 PiP（16:9），`supportsPictureInPicture` |
| 逐字歌词 | 播放页按帧插值推进（`withFrameNanos`，仅重绘当前行），悬浮窗 50ms 插值；位置回调 250ms 一次也不会顿；非行内时间戳时按行内时间线性推进 |
| 歌词偏移 | 播放页 -0.5s/+0.5s，设置里可 ±2s 微调并记忆 |
| 歌词翻译 | AI 按行翻译并缓存，播放页当前行下方与悬浮窗第二行显示译文 |
| 收藏分P | 「我喜欢的音乐」/最近播放里点开某个分P时，自动拉取该视频全部分P作为播放队列，并从当前P开始连续播放，不再只播一首 |
| 设置状态 | 设置页改为订阅 ViewModel 状态，切换主题 / 背景 / 滑杆后 chip 与数值即时更新 |
| 一言 | 首页卡片展示一言与出处，点击可换一句 |

扫码弹窗在自动化点击时被系统手势/浮层打断，未截到最终二维码画面；二维码生成与轮询接口已单独用真实请求验证。

修复记录：`io.github.jdpxiaoming:ijkplayer-*:0.0.26` 的 `libijkwdzffmpeg.so` 与 Java 层不匹配，
真机播放时原生崩溃（SIGSEGV，`av_application_on_http_event+24`，`#00` 跳到堆地址）；
换成 `io.github.blankyn:ijkplayer-java/ex_so:0.0.16`（标准 `libijkffmpeg/libijksdl/libijkplayer` 三件套）后正常。

尚未在真机验证：MV 画面渲染、扫码登录弹窗的完整扫码、方块电台封面补全（构建机网络到 muysky 被断开）。
应用内诊断日志写入 `files/diag.log`，可用 `adb shell run-as com.bilimusic.player cat files/diag.log` 查看。

## 8. 已知限制

- 播放内核换成 **ijkplayer**（B 站开源，已停止维护），只打包 `arm64-v8a` / `armeabi-v7a`，不支持 x86 模拟器；APK 约 36 MB。
- 硬解对部分机型/编码可能失败，默认「硬解失败自动转软解」；仍失败可在设置里强制软解。
- 通知栏 / 锁屏 / vivo 原子播放器由 `MediaSessionCompat` + `MediaStyle` 提供，行为与之前 Media3 版本一致，但需要实机确认各 ROM 表现。
- 封面补全按歌名严格匹配，**只对“标题就是歌名”的条目有效**；像「2026全网热播必听循环歌单」「144首华语金曲」这类合集/盘点标题无法映射到单曲，会保持 B 站封面。
- 播放页封面会优先使用已匹配封面，并在切歌时实时补全（与列表的封面来源设置无关）。
- 方块电台（music.muysky.cn）用于歌词与封面兜底：按歌名匹配，失败时保持原内容，不影响播放。
- 音频流是 DASH 的 fMP4 分片，由 ijkplayer 顺序播放；Hi-Res / 杜比是否出现取决于视频音轨与账号权限。
- 播放地址有效期约 120 分钟，长时间暂停后继续播放可能需要重新进入歌曲。
- 歌词来自视频字幕或方块电台（QQ 音乐库按歌名匹配），匹配不到时可手动导入 LRC。
- 仅支持公开内容；付费 / 充电专属 / 地区限制视频可能取流失败。
- 本项目仅用于学习与个人使用，音乐版权归原作者与哔哩哔哩所有。

## 开源协议

本项目使用 [MIT License](LICENSE)。

## 免责声明

- 本项目仅用于学习与个人使用，不提供、不存储任何音视频内容。
- 所有内容版权归原作者与哔哩哔哩所有；请遵守 B 站用户协议与相关法律法规。
- 内置的 AI 纠错功能需要你在设置里自行填写 OpenAI 兼容网关的 API Key，Key 仅保存在本机。
