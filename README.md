<p align="center">
  <img src="app/src/main/res/mipmap-hdpi/logo_round.webp" width="128" alt="JMcomic Next logo">
</p>

<h1 align="center">JMcomic Next</h1>

<p align="center">用 Jetpack Compose 重写的 JM 漫画客户端 · Android 手机端</p>

<p align="center">
  <img src="https://img.shields.io/github/v/release/G1oow/jmcomic-next" alt="最新 Release">
  <img src="https://img.shields.io/badge/Android-6.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 6.0+">
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.4.21">
  <img src="https://img.shields.io/badge/Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/license-GPL--3.0-green" alt="GPL-3.0">
</p>

> [!WARNING]
> 本项目包含 NSFW 内容。请根据自身情况与当地法律法规谨慎使用。

JMcomic Next 是一个 Android 漫画客户端：界面使用 Kotlin、Jetpack Compose 与 Material 3 实现，默认使用 [JUKOMU/JMComic-Api-Java](https://github.com/JUKOMU/JMComic-Api-Java) 作为内置数据源，同时保留可切换的网络 API 入口。应用只有 `:app` 一个 Android 模块（Android 6.0+），网络、缓存、下载、AI 对话统一按 `Service / DAO / Storage → Repository → ViewModel → StateFlow → Composable` 分层。

本仓库是 [HongShi2333/jmcomic-next](https://github.com/HongShi2333/jmcomic-next) 的 fork，在此基础上持续二次开发。

## 与上游的差异

上游 `HongShi2333/jmcomic-next` 停在 v1.2.6；本仓库已迭代到 v1.3.0，保持 `applicationId`、数据分层与基础功能不变。相对上游，主要新增与改动如下：

| 方向 | 本仓库新增 / 改进 |
| --- | --- |
| 界面与动效 | 顶栏与底栏改为悬浮胶囊，随列表滚动自动收起并归还空间；页面标题并入列表首位、首页隐藏标题；按方向执行 Material 3 切页与阅读页转场；宽屏自动切换侧边导航；优化全局 Toast 提示样式与连续提示体验；修复状态栏 inset、收藏页工具条跳动与未登录收藏页卡住的问题 |
| 列表与分页 | 首页、搜索、排行、每周必看、收藏、历史、下载完成列表移除手动「上一页 / 下一页」与页码胶囊，改为触底无缝加载；首页内置分类（同人、单本、短篇、热门等）边滑边按页加载更多 |
| 阅读体验 | 新增自动翻页：间隔 200 毫秒到 60 秒可调（默认 3 秒）、按钮外圈显示剩余进度、章末自动停止、翻页期间保持屏幕常亮；新增章节边界弹性确认：滚动到章末 / 章首或翻页停在首尾页后继续拖动出现阻尼位移与松手切章提示，拖回可取消，可在阅读设置关闭 |
| 内容过滤 | 「屏蔽标签」统一为一份全局列表，升级时自动合并旧的排除模板与首页排除标签，对首页、搜索、排行、周推荐、收藏、历史、相关推荐全部生效，详情页长按标签即可屏蔽或取消屏蔽；新增评论区关键词屏蔽：支持自定义词与 4 组广告预设（外链与站外引流、社交引流与加群、博彩与灰产广告、卖片与付费资源），忽略大小写与全角 |
| 内置 API 与网络 | 内置依赖升级至 JMComic-Api-Java v2.0.0，官方 APP API 版本对齐 2.1.15，内置客户端不再覆盖库内版本号而遵循库内置与服务端动态版本；登录会话与 Cookie 交由 v2.0.0 客户端托管，支持 JWT / AVS Cookie 自动续登与退出清理；校准内置线路池并剔除失效域名；冷启动复用上次最快域名，某条线路异常时自动换线；修复内置 API 章节图片获取失败与误报 404；新增「线路延迟检测」页，对内置 API、网络 API 与图片 CDN 做真实连通性测速，可一键选用最快或点击条目设为优先线路 |
| 请求与提示 | 新增静默错误注解 `@SilentHttpError`：启动期自动重登、首页偏好推荐等后台请求失败不再弹出网络错误提示 |
| 应用更新与发布 | 应用内检查更新指向本仓库 GitHub Releases，每次冷启动检查一次，支持跳过版本与手动检查；默认走 `edgeone.gh-proxy.org` 镜像，`hk.gh-proxy.org`、`wget.la` 与直连自动备用，可在检查更新页切换更新线路；下载落盘前校验 ZIP 魔数，支持通知栏进度并在完成后拉起安装器；CI 使用项目自有签名自动发布 GitHub Release |
| 工程与其他 | 版本来源统一为 `version.properties`；移除 Wear OS 手表端模块，仅维护 `:app`；补充版本比较、线路测速、标签与评论过滤、分页、切页状态、章节解析等单元测试；新增 `AGENTS.md` 与 `docs/` 记录 |

仓库关系：

- 上游基础仓库：[HongShi2333/jmcomic-next](https://github.com/HongShi2333/jmcomic-next)
- 当前维护仓库：[G1oow/jmcomic-next](https://github.com/G1oow/jmcomic-next)，提交、CI 构建与 Releases 都在这里
- 更早的原始项目：[Dedicatus546/jm-mobile](https://github.com/Dedicatus546/jm-mobile)

## 截图

> [!NOTE]
> README 中的截图使用临时隐藏封面的调试包拍摄，仅展示界面结构与功能，不包含 NSFW 内容；正式发行版会正常显示漫画封面与完整内容，不受此限制。

<p align="center">
  <img src="readme-assets/首页.jpg" width="24%" alt="首页">
  <img src="readme-assets/详情（日间模式）.jpg" width="24%" alt="详情（日间模式）">
  <img src="readme-assets/详情（夜间模式）.jpg" width="24%" alt="详情（夜间模式）">
  <img src="readme-assets/每周必看.jpg" width="24%" alt="每周必看">
</p>

<p align="center">
  <img src="readme-assets/搜索.jpg" width="24%" alt="搜索">
  <img src="readme-assets/个人中心.jpg" width="24%" alt="个人中心">
  <img src="readme-assets/设置.jpg" width="24%" alt="设置">
  <img src="readme-assets/关于.jpg" width="24%" alt="关于">
</p>

<p align="center">
  <img src="readme-assets/线路延迟检测.jpg" width="24%" alt="线路延迟检测">
  <img src="readme-assets/检查更新.jpg" width="24%" alt="检查更新">
  <img src="readme-assets/屏蔽标签.jpg" width="24%" alt="屏蔽标签">
  <img src="readme-assets/评论区关键词屏蔽.jpg" width="24%" alt="评论区关键词屏蔽">
</p>

## 功能

### 浏览与发现

- 首页轮播推荐、分类入口与自定义分类排序；网格列数可固定或自适应。
- 推荐来源可选内置推荐、网络推荐或基于账号偏好的个性化推荐。
- 搜索支持关键词、`-tag` 排除语法、主分类筛选、排序方式与搜索历史；内置 / 混合模式额外支持「最旧」排序与年份 / 月份筛选。
- 从任意标签或分类进入日榜 / 周榜 / 月榜。
- 详情页展示封面、作者、标签、章节、评论与相关推荐，支持收藏、点赞与评论回复。
- 每周必看按期数与分栏请求服务端分页，跨页去重并处理空页、重复页与总数结束；收藏列表支持按收藏时间 / 漫画更新时间原生排序；各列表触底自动加载下一批。
- 漫画评论页与「我的评论」支持删除本人发布的顶层评论与回复，确认后删除并刷新列表（网络模式不支持时给出明确提示）。

### 阅读

- 滚动、分页、点击三种阅读模式，点击区支持 `default` 与 `side` 两种布局。
- 自动翻页：间隔 200 毫秒到 60 秒可调（支持秒 / 毫秒录入，默认 3 秒）；按钮外圈显示剩余进度，翻到章末自动停止，运行期间屏幕常亮。
- 章节边界弹性确认：滚动到章末 / 章首或翻页停在首尾页后继续拖动，内容带阻尼位移并提示松手切换上下章，拖回可取消。
- 音量键翻页、亮度调节；记住上次阅读的章节与页码，章节选择器标记已读章节。
- 按前后范围预解码图片，支持并发解码上限与内存优化开关。
- 长按图片保存到相册，默认关闭，开启后仍需在弹窗中二次确认。
- 图片以原始尺寸解码后再做切片还原，规避缩放导致的错位与白线。

### 下载与缓存

- WorkManager 后台下载，Room 记录进度、状态与分组信息，通知栏显示进度并支持重试。
- 下载目录可留在应用私有目录，也可通过系统目录授权（SAF）放到外部存储，支持后台迁移与持续进度通知。
- 离线阅读支持图片目录与 zip 包两种来源。
- 缓存完整性检查（关闭 / 配置与封面 / 全量）；缓存清理页可按类别清理封面、漫画、解码与导出临时文件。
- 已缓存漫画可导出为 PDF。

### 内容过滤

- 本地屏蔽标签：全局单列表，保存在本机并对首页、搜索、排行、周推荐、收藏、历史与相关推荐生效；可在「设置 → 屏蔽标签」管理，也可在详情页长按标签直接屏蔽或取消屏蔽。同一页面提供「JM 账号屏蔽标签（服务端）」入口管理账号级设置；两套机制相互独立，本地列表不会自动上传到账号，账号设置也不影响本地过滤与备份恢复。
- 内置 API 列表不返回标签时，首页与相关推荐会先做详情校验再展示；校验结果与搜索、排行共用 30 天详情标签缓存。
- 评论区关键词屏蔽：支持自定义关键词（逗号、分号或换行批量添加）与 4 组广告预设（外链与站外引流、社交引流与加群、博彩与灰产广告、卖片与付费资源），匹配回复与昵称，忽略大小写与全角。

### 签到与账号

- 每日签到展示服务端返回的金币 / 经验奖励回执；内置 / 混合模式支持查看补签额度与指定日期补签（日期不晚于今天），并可按年份查看签到历史月份卡片（有图片时展示图片）。
- JM 账号级屏蔽标签：读取账号的编辑权限、等级、锁定原因、冷却与下次可编辑时间、下次确认预览及可选 / 已保存标签，确认后全量保存或清空，保存后重新读取核对；该设置保存在服务端，仅内置 / 混合模式且已登录可用，与本地屏蔽标签相互独立，不会自动上传本地列表。

### 隐私与安全

- 应用锁：密码、图案、生物识别，解锁规则可选「任一通过」或「全部通过」。
- 胁迫凭据：输入预设的密码或图案后进入电子木鱼伪装页，不会解锁主应用。
- 桌面图标伪装：可在 JMcomic、系统工具、相册、木鱼之间切换。
- 启用 `FLAG_SECURE` 阻止截图与任务预览，切到后台时再盖一层纯色遮挡。
- 本地敏感数据经 `SecureStorage` 统一加密，优先使用 Android Keystore 的 AES/GCM 密钥。
- 备份与恢复：导出带访问保护的备份，覆盖设置、下载路径、AI 会话、人设与缓存索引，不保存应用锁凭据。

### 网络与数据源

- 数据源支持 `builtin`（内置 JMComic-Api-Java 客户端）、`network`（Retrofit 请求本地设置的 API 域名）与 `mixed`（内置优先，失败回退同章节网络接口）。
- 内置客户端在仓库间共享同一个 `JmApiClient`，登录态与 Cookie 复用；依赖 JMComic-Api-Java v2.0.0，官方 APP API 版本对齐 2.1.15，并遵循库内置版本与服务端 `/setting` 下发的动态版本（应用不再覆盖库内版本号）。
- 内置登录会话（JWT、AVS Cookie、自动续登、跨源隔离）与 Cookie 由 v2.0.0 客户端托管；应用负责导入已保存 Cookie、登录后回写、Cookie 变化同步与退出时清理服务端会话及本地 Cookie。
- 网络模式兼容边界：保留首页、搜索、详情、阅读、收藏、每周必看与今日签到等既有能力；不支持「最旧」排序与年份 / 月份筛选（选项隐藏、排序回退为最新）、指定日期补签、签到历史、删除评论与 JM 账号级屏蔽标签（入口隐藏或返回明确的不支持提示）。
- 冷启动复用上次探测到的最快域名；内置客户端在线路异常时自动换线；Android 6 上使用兼容域名避免启动等待。
- 「线路延迟检测」页可测内置 API、网络 API 与图片 CDN 的真实延迟，支持一键选用最快或点击条目设为优先线路。
- DoH 作为进程级 `Dns` 实现，支持内置与自定义服务器、延迟测速与启动自动启用。
- 启动期与后台静默请求失败不弹网络错误提示。

### 外观与交互

- 主题跟随系统 / 浅色 / 深色；配色支持预设方案、莫奈取色与自定义主色 / 辅助色 / 第三色。
- 悬浮胶囊顶栏与底栏随滚动收起；页面切页、阅读页进入退出使用 Material 3 动效，系统关闭动画时自动降级。
- 宽屏自动切换为侧边导航栏；全局提示统一由 `ToastManager` 与 `AppToastHost` 呈现。

### AI 助手

- 流式对话与 Markdown 渲染，思考块可折叠。
- 可在两个上游模型间切换，支持多个联网搜索引擎与自定义人设（Persona）管理。
- 会话保存在本地，可纳入备份。

### 更新与维护

- 「设置 → 检查更新」可手动检查，每次冷启动也会静默检查一次；支持跳过某个版本。
- 更新默认经 `edgeone.gh-proxy.org` 镜像，失败时按 `hk.gh-proxy.org`、`wget.la` 与直连依次备用；可在检查更新页切换更新线路。
- 应用内下载支持后台下载、暂停、通知栏进度，完成后调起系统安装器；下载前校验 ZIP 魔数，避免把镜像错误页当成安装包。
- 剪贴板识别与「提取编码」页：从分享文案里提取数字并直接拉取漫画详情。
- 运行日志查看器，方便反馈问题。

## 技术栈

| 类型 | 使用内容 |
| --- | --- |
| 语言 | Kotlin 2.4.21，JVM 17 |
| UI | Jetpack Compose（BOM 2026.01.00）、Material 3、Material Icons Extended |
| 导航 | AndroidX Navigation Compose |
| 架构与状态 | ViewModel、StateFlow、Compose State |
| 依赖注入 | Koin 4.2.0 |
| 网络 | Retrofit 3.0.0、OkHttp 4.12.0、Gson、jsoup |
| 内置数据源 | JMComic-Api-Java v2.0.0 |
| 图片加载 | Coil 2.7.0 |
| 本地数据库 | Room 2.8.4、Room Paging |
| 分页 | Paging 3.4.2 |
| 后台任务 | WorkManager 2.11.1 |
| 日历组件 | Kizitonwose Calendar Compose 2.10.0 |
| 构建 | Gradle 9.5.1、AGP 9.1.0、KSP 2.3.4、Gradle Kotlin DSL |

## 项目结构

```text
.
├── app/                         手机端 Android 应用模块（:app）
│   ├── build.gradle.kts         应用构建配置、版本读取、发布签名
│   ├── proguard-rules.pro       Release 混淆规则
│   └── src/main/
│       ├── AndroidManifest.xml  权限、入口 Activity、桌面图标别名
│       ├── java/com/par9uet/jm/ Kotlin 源码
│       └── res/                 图标、主题、字符串等资源
├── gradle/libs.versions.toml    依赖与插件版本目录
├── readme-assets/               README 截图
├── docs/                        调试与验证记录
├── tools/                       一次性验证脚本
├── AGENTS.md                    仓库约定与开发规范
├── CHANGELOG.md                 面向用户的版本变更记录
├── LICENSE                      GPL-3.0
├── version.properties           唯一的版本号来源
└── settings.gradle.kts          仓库源与模块声明
```

| 模块 | applicationId | minSdk | 说明 |
| --- | --- | --- | --- |
| `:app` | `jmcomicoi.net` | 23 | 手机端 |

模块的 `namespace` 是 `com.par9uet.jm`。`applicationId` 与 `namespace` 一旦改动，已安装用户将无法覆盖升级，源码与资源引用也会大面积失效，不要修改。

核心源码位于 `app/src/main/java/com/par9uet/jm`：

```text
com.par9uet.jm
├── cache/          缓存目录、封面缓存、下载缓存格式与迁移
├── coil/           Coil ImageLoader 配置
├── data/models/    业务数据模型（Gson / Room 会被反射读取）
├── database/       Room 数据库、DAO、下载任务实体
├── di/             Koin 模块：App / Coil / Comic / Database / Retrofit / User
├── network/        DoH、封面地址解析、线路延迟检测、时间排行抓取
├── repository/     接口与 impl/，网络与本地数据的唯一入口
├── retrofit/       Service、拦截器、静默错误注解、响应转换、响应模型
├── storage/        SharedPreferences 封装、加解密、更新与域名缓存
├── store/          全局状态（用户、设置、下载、更新、备份、初始化）
├── task/           AppInitTask 启动任务接口
├── ui/             Compose 页面、组件、主题、ViewModel、分页源
├── utils/          通用工具、PDF 导出、Markdown、日志、图片处理
├── worker/         WorkManager 后台任务
├── App.kt          Compose 应用根节点（开屏、锁屏、警告与更新弹窗）
├── JmApplication.kt Application，启动 Koin 与 WorkManager 注入
└── MainActivity.kt Activity 入口，启用 edge-to-edge 并挂载 Compose
```

## 环境要求

- JDK 17 或更高版本（CI 使用 Temurin 21）。
- Android SDK：`platforms;android-36` 与 `build-tools;36.0.0`。
- 能识别 AGP 9.1 的 Android Studio，或直接使用命令行构建。
- Gradle Wrapper 已包含在仓库中，请始终使用 `gradlew` / `gradlew.bat`。

> [!TIP]
> 仓库默认走阿里云 Maven 镜像与腾讯的 Gradle 分发镜像；在海外网络下可换回 `google()`、`mavenCentral()` 与官方 `services.gradle.org`。CI 通过 init script 切回官方仓库，改动仓库源时两边都要考虑。

## 快速开始

```bash
git clone https://github.com/G1oow/jmcomic-next.git
cd jmcomic-next
```

用 Android Studio 打开仓库根目录，等待 Gradle 同步完成后运行 `app` 模块。首次同步会自动生成 `local.properties`，该文件记录本机 SDK 路径，不要提交。

常用命令：

| 目的 | 命令 |
| --- | --- |
| 编译 Kotlin | `gradlew.bat :app:compileDebugKotlin` |
| 单元测试 | `gradlew.bat :app:testDebugUnitTest` |
| Lint | `gradlew.bat :app:lintDebug` |
| Debug APK | `gradlew.bat :app:assembleDebug` |
| Release APK | `gradlew.bat :app:assembleRelease` |

Linux / macOS 把 `gradlew.bat` 换成 `./gradlew` 即可。产物文件名带版本号和 Git 短 hash：

```text
jm-mobile_v{versionName}_{gitHash}.apk
```

### 发布签名

`release` 变体使用项目自有密钥，配置来源优先级为 `secrets.properties`（本地，已忽略）→ 同名环境变量：

| 键 | 说明 |
| --- | --- |
| `JM_RELEASE_STORE_FILE` | keystore 路径，放在仓库之外 |
| `JM_RELEASE_STORE_PASSWORD` | keystore 口令 |
| `JM_RELEASE_KEY_ALIAS` | 密钥别名 |
| `JM_RELEASE_KEY_PASSWORD` | 密钥口令，缺省时回退到 store 口令 |
| `JM_REQUIRE_RELEASE_SIGNING` | 设为 `true` 时缺少配置直接构建失败 |

可参考仓库内的 `secrets.properties.example` 生成自己的 `secrets.properties`。

> [!IMPORTANT]
> 未配置签名时 release 会回退到 debug 签名并打印警告。debug keystore 由构建机自动生成，**每台机器、每次 CI 都不同**，这类产物只能自用，无法覆盖安装或对外分发。

## 架构概览

### 数据流

```text
Retrofit Service / Room DAO / SecureStorage
                ↓
           Repository
                ↓
           ViewModel
                ↓
      StateFlow / Compose State
                ↓
        Composable Screen
```

UI 状态优先复用 `ui/models` 中的 `CommonUIState`、`ListUIState`、`PageAppendUIState`，分页列表走 Paging 3（`ui/pagingSource`）。

### 依赖注入

`JmApplication` 在启动时通过 Koin 注册以下模块：

| 模块 | 内容 |
| --- | --- |
| `appModule` | 协程作用域、各 Storage、Manager、AI 仓库、全局 ViewModel |
| `coilModule` | 全局 `ImageLoader` 与封面缓存 |
| `comicModule` | 漫画仓库、标签过滤器与漫画相关 ViewModel |
| `retrofitModule` | Retrofit、OkHttp、拦截器与 Service |
| `userModule` | 用户仓库与用户 ViewModel |
| `databaseModule` | Room 数据库、下载 DAO、下载 Manager、下载与缓存迁移 Worker |

### 启动流程

`App` 先读取本地设置决定是否锁屏，再调用 `GlobalViewModel.init()`。初始化任务来自所有实现 `AppInitTask` 的对象，按 `AppTaskInfo.sort` 串行执行：本地设置 → DoH 与 Retrofit 配置 → 远端设置 → 用户与搜索历史 → 阅读历史。全部完成后 `InitManager` 的 `deferred` 被完成，网络请求可通过 `InitInterceptor` 等待初始化状态。启动期的自动重登、偏好推荐等静默请求失败不会弹出错误提示；开屏过渡在首页首批数据到达或点击「跳过」后结束。

### 页面导航

主导航定义在 `ui/screens/AppScreen.kt`，默认入口为 `tab/home`；底部 Tab 为首页、AI（可选入口）、收藏、个人中心，宽屏自动切换为侧边导航栏。

| 路由 | 页面 |
| --- | --- |
| `tab/{tabName}` | 底部 Tab 容器 |
| `comicDetail/{id}` | 漫画详情 |
| `comicChapter/{id}?currentChapterId={cid}` | 章节列表 |
| `comicRead/{id}` / `localComicRead/{id}` | 在线阅读 / 本地阅读 |
| `comicSearch?searchContent=…&mainTag={id}` / `comicSearchResult/{searchContent}?mainTag={id}` | 搜索入口与搜索结果 |
| `comicRanking/{targetType}/{targetValue}?period={period}` | 日 / 周 / 月排行 |
| `comicRecommend` / `comicRelate/{id}` / `comment/{comicId}` | 每周必看 / 相关推荐 / 评论 |
| `download` / `downloadComicDetail/{id}` | 下载管理 / 已缓存漫画详情 |
| `userCollectComic` / `userHistoryComic` / `userHistoryComment` | 收藏、阅读历史、评论历史 |
| `appLocalSetting` | 本地设置 |
| `appLockSetting` / `colorPalette` / `blockedTags` / `accountBlockedTags` / `commentFilterSetting` | 应用锁、配色、本地屏蔽标签、账号屏蔽标签、评论关键词屏蔽 |
| `dohSetting` / `routeLatency` / `cacheCleanup` / `backupRestore` | DoH、线路延迟检测、缓存清理、备份恢复 |
| `checkUpdate` / `personaManager` / `logViewer` / `about` | 检查更新、人设管理、日志、关于 |
| `sign` / `login` / `extractCode` | 签到、登录、提取编码 |

## 关键实现

### 数据源、网络与线路检测

- `builtin`：通过 JMComic-Api-Java v2.0.0 的内置客户端直接解析站点，共享同一个 `JmApiClient` 实例；JWT、AVS Cookie、自动续登与跨源隔离由客户端托管，登录态与 Cookie 在仓库之间复用，启动时导入已保存 Cookie、登录成功后回写、外部变化按 Cookie 指纹同步、退出登录调用库 `logout()` 并清空本地 Cookie。
- `network`：Retrofit 请求本地设置里的 API 域名，域名由 `BaseUrlInterceptor` 在运行时替换。
- `mixed`：先走内置客户端，解析失败时回退到同章节的网络接口。

`EmbeddedClientManager` 会通过 `FastDomainStorage` 缓存探测到的最快域名，冷启动直接复用；Android 6 上使用一组验证过的兼容域名避免启动等待，内置客户端在某条线路异常时也会自动换线。内置与网络 API 使用统一的官方版本常量 `APP_API_VERSION = "2.1.15"`；内置客户端不覆盖库内 `APP_VERSION`，遵循库内置 2.1.15 与服务端 `/setting` 下发的 `jm3_version` 动态版本。内置请求按 v2.0.0 规则签名（GET 版本段为空，POST 携带版本），域名初始化、线路探测与直连章节请求复用同一套签名逻辑；`io.github.jukomu` 在阿里云镜像仓库中排除，直接由 Maven Central 解析，避免镜像缺少 v2.0.0 制品时只命中 POM 无法回退，也兼容 CI 切回官方仓库。网络读请求统一包裹在 `retryNetworkRequest` 中，失败按退避策略重试；标注 `@SilentHttpError` 的后台请求失败时不弹错误提示。`RouteLatencyProber` 使用应用 DoH 与 TLS 兼容配置执行真实连通性测速，供线路延迟检测页与「选用最快」使用。`DoH` 作为进程级 `Dns` 实现，可让所有应用自有的 OkHttp 客户端走加密 DNS。

漫画图片列表不是标准 JSON：内置客户端与网络接口都会拿到章节页面，再由 `retrofit/DataDecode.kt` 中的解析逻辑提取图片地址、扰乱阈值与速度参数。

### 图片解码

`ComicPicImageState` 负责加载、扰乱还原与本地解码缓存：

- 以原始尺寸解码，避免缩放出白线。
- GIF、漫画 ID 不高于扰乱阈值，或服务端速度参数为 `1` 时不做切片还原。
- 需要还原时以 `comicId + page` 的 MD5 作为 seed，纵向分片后重绘为正确顺序。
- 解码结果以 WebP 写入 `cacheDir/pic_decode/{comicId}`，下次直接读缓存。

### 下载与缓存目录

| 目录 | 内容 |
| --- | --- |
| `filesDir/download/{comicId}` | 漫画正文、`config.json`、封面与章节 |
| `cacheDir/pic_decode/{comicId}` | 阅读页解码缓存 |
| `cacheDir/comic_covers` | Coil 封面缓存，可被系统回收 |
| `cacheDir/common` | 其他临时文件 |

漫画属于用户数据，因此放在 `filesDir` 而不是 `cacheDir`；旧版 `cacheDir/download` 会在启动时迁移到新位置。下载记录保存在 Room 的 `download_comics` 表（数据库版本 4），字段包括 `id`、`name`、`authorList`、`tagList`、`coverPath`、`zipPath`、`progress`、`status`、`createTime`、`groupId`、`groupName`、`chapterName`。

### 屏蔽与过滤

本地屏蔽标签由 `BlockedTags.kt` 负责归一化与旧配置合并，`ComicTagFilter` 负责在各列表与详情校验中统一过滤，详情标签结果经 `ComicTagCacheStorage` 缓存 30 天；本地列表随备份导出与恢复，不会自动上传到 JM 账号。

JM 账号级屏蔽标签通过 v2.0.0 的 `getTagsBlock` / `setBlockedTags` 读写：读取编辑权限、等级、锁定原因、冷却与下次可编辑时间、下次确认预览及可选 / 已保存标签；可编辑条件为 `editable && unlocked && levelOk && level >= 8`；保存和清空都会弹出确认框说明全量覆盖与预览，提交完整列表（清空传空列表），成功后重新读取状态核对，失败保留当前选择可重试。该能力与本地列表相互独立，仅内置 / 混合模式且已登录可用。

`CommentKeywordFilter.kt` 归一化大小写与全角后匹配评论内容、回复与昵称，自定义词与启用的预设组会合并成当前生效词表。

### 安全存储与备份

`SecureStorage` 统一序列化并加密写入 SharedPreferences，`CryptoManager` 优先使用 Android Keystore 的 AES/GCM 密钥，不可用时退化为带 `plain:` 前缀的 Base64 编码以兼容异常设备。

备份文件为版本化 JSON（格式版本 4），可选用密码或图案保护，并可选绑定本机生物识别；密码与图案始终是跨设备恢复的保底凭据。备份不保存应用锁凭据，恢复也不会覆盖当前设备的应用锁状态。

## 版本与发布

`version.properties` 是唯一版本来源，`app` 构建读取它：

```properties
VERSION_CODE=148
VERSION_NAME=1.3.0
```

发版规则：

- `VERSION_CODE` 必须为正整数，每次发版 +1，只增不减、不复用历史值。
- `VERSION_NAME` 使用 `MAJOR.MINOR.PATCH`，逐段单调递增，不带 `v` 前缀。
- 标签统一为 `v{VERSION_NAME}`，由 CI 依据 `version.properties` 创建，不要手打。
- 面向用户的变更同步写入 `CHANGELOG.md` 对应版本段落，CI 会把该段落填入 Release 说明。

`.github/workflows/android-release.yml` 在推送 `v*` 标签或手动触发时构建 Release APK（`JM_REQUIRE_RELEASE_SIGNING=true`），并上传 `jm-mobile-release` artifact。构建成功后自动发布 GitHub Release：标签取 `v{VERSION_NAME}`，资产为 `jm-mobile_v*_*.apk`，说明取自 `CHANGELOG.md`，同版本重复构建会覆盖旧资产。发布步骤只在 `main` 分支或 `v*` 标签上执行，分支验证构建只产出 artifact。

需要的仓库 Secrets：`JM_RELEASE_KEYSTORE_BASE64`、`JM_RELEASE_STORE_PASSWORD`、`JM_RELEASE_KEY_ALIAS`、`JM_RELEASE_KEY_PASSWORD`。

### 应用内更新

「设置 → 检查更新」可手动检查，每次冷启动后也会静默检查一次；被「跳过此版本」的版本不再提示。更新源是本仓库（`G1oow/jmcomic-next`）的 GitHub Releases，常量在 `utils/AppUpdateVersion.kt`：

- 读取 `https://api.github.com/repos/G1oow/jmcomic-next/releases/latest`，按 `VERSION_NAME` 逐段比较版本。
- 更新线路默认「自动」：检查更新前并发探测各线路延迟，按延迟选优后依次回退；下载 APK 前按资产实测吞吐排序。也可在检查更新页手动指定线路，手动选直连时只走 GitHub 不回退镜像；「测速」按钮可刷新各线路延迟。
- 线路能力不同：`edgeone`、`hk.gh-proxy.org`、`wget.la`、`gh-proxy.com` 可代理 API 用于检查更新；`monlor`、`ddayh`、`ghproxy.053000.xyz` 仅参与 APK 下载，不参与 API 检查。
- 支持应用内下载（暂停、后台下载、通知进度），下载前校验 ZIP 魔数，完成后调起系统安装器。
- Release 必须是非草稿、非预发布并标记为 latest，否则永远检测不到更新。

> [!IMPORTANT]
> 换仓库时要同步修改 `utils/AppUpdateVersion.kt` 中的常量；已发布的 Release 与标签不要删除或改名，用户端的检查与下载链接都指向它们。

## 开发约定

- 代码结构、命名、Compose 与状态规范见 `AGENTS.md`，改动前先读一遍。
- 新增页面：`ui/screens` 建 Compose 页面 → 需要状态时在 `ui/viewModel` 加 ViewModel → Koin 注册 → `AppScreen.kt` 加路由 → 需要 Tab 入口时改 `tabScreen`。
- 新增接口：`retrofit/service` 加方法 → `retrofit/model` 加响应模型 → `repository` 加抽象方法 → `repository/impl` 用 `safeApiCall` / `safeStringCall` 包装 → ViewModel 消费。
- 新增持久化：小体量配置走 `storage/` + `SecureStorage`；需要查询与分页的数据新增 Room Entity / DAO 并注册到 `databaseModule`。
- 新增后台任务：在 `worker/` 实现 Worker，通过 Koin 注册，禁止在 UI 层直接起长任务。
- 提交前至少跑一次 `:app:compileDebugKotlin`；纯逻辑改动补单元测试并跑 `:app:testDebugUnitTest`；改构建脚本、R8 规则或 workflow 时额外跑 `:app:assembleRelease`。

## 常见问题

### Gradle 同步失败

先确认 Android Studio、JDK、Android SDK 版本：项目使用 AGP 9.1、Kotlin 2.4 与 Compose BOM 2026.01，旧版 IDE 可能无法识别插件或 `compileSdk 36`。网络受限时检查 `settings.gradle.kts` 的镜像配置。

### 接口请求失败或很慢

先在「设置 → 线路延迟检测」查看内置 API、网络 API 与图片 CDN 的延迟，一键选用最快或点击条目切换优先线路；也可切换数据源（内置 / 网络 / 混合）或开启 DoH。baseUrl 是运行时动态替换的，实际地址取决于本地设置与拦截器。

### 检查更新失败或下载卡住

在「设置 → 检查更新」的「更新线路」中切换其他镜像或直连 GitHub，切换后立即生效。下载过程中镜像超时或返回错误页时也会自动尝试备用线路。

### 图片显示白线或错位

阅读页依赖原始尺寸解码与本地解码缓存。可尝试清理应用缓存后重新打开；若只在特定分流下出现，切换到其他图片分流再试。

### 下载任务一直失败

下载依赖网络、图片域名、解码与本地写入。先确认在线阅读正常，再检查下载目录是否有该漫画的目录与 `config.json`，必要时用「缓存完整性检查」定位缺失文件。

### PDF 导出失败

导出需要系统目录授权，请选择可写目录，并确认对应漫画已完成缓存、本地图片可读。

### 忘记应用锁

应用锁凭据只保存在本地且不可绕过，重装会清空全部本地数据。建议开启前先做好备份。

## 致谢

本项目离不开 [LINUX DO 论坛](https://linux.do) 与 [RawChat 团队](https://linux.do/u/RawChat) 的支持，也感谢上游基础仓库 [HongShi2333/jmcomic-next](https://github.com/HongShi2333/jmcomic-next)、更早的 [Dedicatus546/jm-mobile](https://github.com/Dedicatus546/jm-mobile) 与 [JUKOMU/JMComic-Api-Java](https://github.com/JUKOMU/JMComic-Api-Java)。

<details>
<summary>提交建议与反馈问题的朋友们</summary>

LINUX DO 提供建议的佬友：dijunwanshou、zeroLin、dunxuan、lyston、catnap、JasonGui、sswh317、Jealousy、lxy521031、Timothy、sylarQAQ、cftyhn、chowhound。

GitHub 提交 issue 的朋友：yinshu2002、lyston11、Nines70、lin39c5bb、ZhangXusen、Luo923、snakeJohn、franklleee、788gdd、ban-code-art、EntID-Ke、yevonou、j1v-software、Hanestl、LanHuXiangYuan、yxxbc、Yanzietta、funnytime75、xiban123、plane714、swhje。

为项目添砖加瓦的朋友：Jea1ousy、linze0721、hifumi_mizuhara、serious198706、funnytime75。

以及一直提出需求的 QQ 群友们。

</details>

## 免责声明

本项目仅供学习、研究与技术交流使用。项目作者与任何第三方服务、原始应用或内容提供方无关。

使用者应自行遵守当地法律法规以及相关服务条款。因使用本项目产生的任何法律、版权、账号、数据或财务风险均由使用者自行承担。许可证见仓库中的 `LICENSE`（GPL-3.0），上游基础仓库与原始项目的版权、许可信息请参考 `HongShi2333/jmcomic-next` 与 `Dedicatus546/jm-mobile`。
