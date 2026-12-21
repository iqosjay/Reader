# Reader

Reader 是一款 Android 离线小说阅读器，支持 **TXT 和无 DRM 的 EPUB**。可以从手机导入文件，也可以让电脑浏览器通过局域网传书。书籍、阅读进度和笔记保存在设备上，导入后即可离线阅读。

**[下载 Reader 1.0.0（APK）](./app_1.0.0.apk?raw=true)** · Release · 15.85 MiB · Android 7.0（API 24）及以上

`versionName` 为 `1.0.0`，`versionCode` 为 `1`。安装包使用公开测试密钥签名。请从本仓库下载，更新前建议备份书籍和笔记。

[导入第一本书](#从书架开始) · [Wi-Fi 传书](#wi-fi-传书) · [阅读操作](#阅读与自动翻页) · [从源码构建](#从源码构建) · [工程结构](#工程结构)

## 功能一览

| 功能 | 可以做什么 |
| --- | --- |
| 书架 | 批量导入、分组管理、拖动排序、搜索书名和作者，从桌面组件继续阅读 |
| 文本解析 | 自动识别 UTF-8、UTF-16、GB18030 和 Big5 编码，自定义 TXT 章节匹配规则 |
| 阅读 | 仿真、覆盖、平移、弧面、上下滚动和无动画翻页，支持拖动页角、横屏双页和音量键翻页 |
| 自动阅读 | 调节自动翻页速度，选择滚屏或覆盖，使用设备上的离线语音包朗读 |
| 标注与记录 | 全文搜索、书签、划线、笔记、阅读统计和本地备份 |
| 界面 | 256 种主题色、深浅模式、自定义字体和纸张、电子墨水屏模式 |

界面支持简体中文、繁体中文、英文和日语。默认跟随系统，未匹配到支持的语言时使用简体中文。点书架右上角的三点菜单，选择「设置 → 语言」可手动切换。

## 从书架开始

1. 点书架右下角的「＋ → 本机导入」，选择本地文件或文件夹。也可以在系统文件管理器中用 Reader 打开一本书。
2. 点封面或书名进入详情页，选择「开始阅读」。在这里也可以查看目录、管理笔记、更换封面，以及调整分组和 TXT 解析规则。
3. 下次打开书架时，顶部的「最近阅读」卡片会显示书名、作者和上次读到的章节或进度。点「继续阅读」即可回到上次的位置。

从详情页或书架顶部开始阅读时，封面会沿书脊翻开，逐渐露出上次读到的书页。开书途中按返回，封面会从当前位置原路合上。退出阅读时，当前书页会收回原来的封面位置。电子墨水屏模式、无动画翻页、动画时长设为零或关闭系统动画时会跳过开合动画。

当前版本只支持导入已有文件。「网络导入」仅显示版权提示。要从电脑传书，请使用「本机导入」中的 Wi-Fi 传书。

## Wi-Fi 传书

1. 让手机和电脑连接同一个可信局域网。在手机上点「＋ → 本机导入 → Wi-Fi 传书」，开启服务。
2. 在电脑浏览器中打开手机上显示的地址。用 Reader 的「扫一扫」扫描网页二维码，也可以从相册选择二维码图片。二维码有效期为 2 分钟，只能使用一次。
3. 在浏览器中选择 TXT 或 EPUB 并发送。传输期间请保持手机传书页打开。每次只授权一个浏览器标签页，换用其他标签页时须重新扫码。
4. 传输完成后，点「停止传书」或退出传书页断开连接。

开启 VPN 时，Reader 会选择手机 Wi-Fi 网络的局域网地址。Wi-Fi 断开或该地址失效时，传书服务会停止。重新开启服务后，请使用页面显示的新地址和端口。

传书使用明文 HTTP，单个文件上限为 512 MiB。新打开的传书网页使用应用当前语言。

## 书架与主题

- 在主书架拖动书籍右侧的手柄，松手后自动保存为「手动排序」。切换到其他排序方式后，可在排序菜单中选回「手动排序」。阅读历史始终按最近阅读时间排列。
- 向上滑动书架时，右下角的「＋」会隐藏。向下滑动即可重新显示。
- 长按书籍进入批量管理，可以分组、移出书架或删除应用内副本。
- 在书籍详情页点「修改书名和作者」，可在同一个弹窗中编辑并保存两项信息。书名必填，作者留空时显示「未知作者」。
- 点搜索图标，搜索框会从点击处以强调色展开，再渐变回主题主色。输入书名或作者即可筛选书籍。点右侧的 × 可清空输入，输入为空时再点即可退出搜索。
- 在「设置 → 应用主题」的四列色板中点选一种主题色，强调色会随主题色和深浅模式自动调整。右上角菜单可切换深浅模式或恢复默认的白色主题。

## 阅读与自动翻页

- 点正文中央打开菜单，点两侧翻页。长按文字选中一个字，拖动两端的手柄时可用放大镜微调选区。松开后可划线、写笔记、添加书签、复制或分享。点选区外或按返回取消选择。
- 点顶部空心书签保存当前位置，点实心书签取消当前页的第一个书签。同一页还有其他书签时，图标保持实心。右上角菜单可搜索全文。
- 在「书签与笔记」中左滑条目即可删除。底部提示会显示 5 秒倒计时，结束前可点按「撤销」恢复最近一次删除的条目。
- 点进度条左右的图标切换到上一章或下一章，长按可查看操作提示。长章节在目录中只显示一次。读到同一章的后半段时，打开目录仍会选中原章名，点「下一章」可直接跳到下一章。
- 章首标题默认使用 30 sp，已手动设置的字号会保留。阅读时会把「第一章你好 GPT」显示为「第一章 你好 GPT」，书籍原文和标注位置保持不变。
- 仿真翻页时，从页面上部或下部横拖会卷起对应页角，从中部横拖会出现竖直折页。覆盖翻页时，上层纸张连同页眉、正文和页脚一起移动，底下的页面保持原位。
- 选择「弧面」后，从正文中部横拖，纸纹和文字会随上层书页一起弯曲，底页保持原位。仿真、覆盖、平移和弧面都可从四角向内拖出折页，拖回原处再松手可取消。
- 横屏双页下，书脊固定在屏幕正中。点右页翻到下一组，点左页回到上一组，点书脊附近打开菜单。选择「弧面」时，右页会卷起，越过书脊盖住左页，回翻时方向相反。翻到书末只剩一页时，右侧留空。
- 点底部「目录」打开侧边抽屉，可切换书签、想法与划线、章节列表，长按标注可修改或删除。点正文或按返回可关闭抽屉。
- 点正文中央，再点底部「亮度」，可选择跟随系统或手动调整阅读亮度。设置会自动保存。
- 设置第一页可修改字号、字体、简繁转换、间距与背景。选择「字体」可导入本地字体并切回系统字体。在「更多背景」中可选择暖白、自定义颜色、导入本地图片，或还原进入面板时的配色与图片。
- 点背景行第一格即可切换到羊皮纸，正文采用深棕色。纸纹延伸到状态栏和导航栏，展开阅读菜单时，上下工具栏沿用对应位置的纸纹。
- 向左滑到设置第二页，点选翻页效果，选中背景会滑到对应的按钮。切换翻页效果会保留阅读位置。横屏双页与上下滚动之间切换时，当前书页会一直显示到新排版就绪，再平滑过渡。
- 设置第二页还可启动自动翻页或朗读、进入更多设置。净化规则每行一条，填写 `原文=>替换内容` 或单独填写要隐藏的文本。朗读使用设备上的离线语音包，可从此页或通知栏停止。
- 自动翻页默认采用覆盖模式，下一页从上往下逐渐展开。点正文暂停，可切换滚屏或覆盖，点击面板外继续。音量上键加速、下键减速。点「退出自动翻页」恢复手动翻页，读到书末也会自动停止。电子墨水屏使用定时切页。

## 文件和数据

导入会复制文件，原文件可以移走。内容相同的文件按 SHA-256 去重。移出书架后仍可在设置中找回。删除应用内副本会同时删除这本书的标注。

备份是未加密的 ZIP 文件，包含书籍原文、用户封面、笔记、统计、字体、纸张和配置。请妥善保存。恢复时按书籍摘要合并，逐本处理，取消后已经恢复的内容会保留。重新选择 TXT 编码或章节规则会重置进度，标注位置也可能发生变化。

## 从源码构建

用 Android Studio 打开仓库根目录。通过 SDK Manager 安装 Android SDK Platform 37、NDK（本地构建使用 `28.2.13676358`）和 CMake `3.22.1`。命令行构建时，设置 `ANDROID_HOME` 或在根目录的 `local.properties` 中配置 `sdk.dir`。

仓库自带 Gradle Wrapper `9.5.0`，Gradle 守护进程使用 [JDK 25](gradle/gradle-daemon-jvm.properties)。首次构建需要联网下载工具链和依赖。

在 Windows PowerShell 中执行以下命令，按需选择 Debug 或 Release 任务。macOS 和 Linux 下将 `.\gradlew.bat` 换成 `./gradlew`。

```powershell
git clone https://github.com/iqosjay/Reader.git
Set-Location Reader
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

| 构建产物 | 路径 |
| --- | --- |
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk` |
| Release APK | `app/build/outputs/apk/release/app-release.apk` |
| Release 混淆映射 | `app/build/outputs/mapping/release/mapping.txt` |

仓库根目录的 `app_1.0.0.apk` 是供下载的 Release 包。更新下载包时，在构建成功后执行以下命令，并同步更新文首的下载链接、大小和下方的校验值。

```powershell
Copy-Item -LiteralPath .\app\build\outputs\apk\release\app-release.apk -Destination .\app_1.0.0.apk
Get-FileHash -LiteralPath .\app_1.0.0.apk -Algorithm SHA256
```

当前下载包的 SHA-256 为 `11BA07AAD2607BF67AE9A5F7A9B7216770E4DDC4A32E65280C9FCEB87F0BFC58`。

Release 启用 R8 代码优化、混淆和资源缩减。排查崩溃时，请使用对应版本的 `mapping.txt` 还原堆栈。

> **签名说明**
>
> Debug 和 Release 均使用仓库中的公开测试密钥 `signing/roy_pub.jks`，任何人都可以用它签名。正式分发前请在 [app/build.gradle.kts](app/build.gradle.kts) 中改用单独保管的私有密钥。签名不同的版本无法直接覆盖安装，卸载前请先备份本地数据。

## 工程结构

Reader 使用 Kotlin、Java 和 Android 原生 View，界面遵循 Material Design 2，业务页面采用 MVP，用 Kotlin 创建 View 和 ViewGroup。桌面小组件保留系统 RemoteViews 所需的 [reader_widget.xml](app/src/main/res/layout/reader_widget.xml)。项目中的模块都包含在本仓库内。

| 模块 | 负责内容 |
| --- | --- |
| app | App、LauncherActivity、虚拟页面基类 BaseActivity、业务页面、书库、偏好、备份、朗读、传书、桌面组件 |
| lib_common | Actionbar、RecyclerListView、EmptyView、基础适配器、MyLogger、SQLite JNI、基于 epoll 的传书服务 |
| [lib_ktv](lib_ktv/README.md) | VirtualActivity、页面栈、生命周期、页面转场和共享元素 |
| lib_parser | TXT 和 EPUB 解析、原始章节与内部分段的索引、按需读取 |
| lib_reader | 排版、正文绘制、翻页、手势、简繁字形转换 |
| lib_theme | 配色、字体与对比度 |

[LauncherActivity](app/src/main/java/com/roy/android/reader/modules/main/LauncherActivity.kt) 是唯一的 Android Activity，负责接收外部文件、桌面组件和朗读通知的请求。它通过 `ActivityLayout` 承载页面，书架 `MainActivity` 是栈底页面。

[VirtualActivity](lib_ktv/src/main/java/lib/roy/ktv/base/VirtualActivity.kt) 无泛型，管理页面生命周期和导航。业务页继承 [BaseActivity](app/src/main/java/com/roy/android/reader/base/BaseActivity.kt) 并实现视图接口，在 `onCreate()` 里通过 `setContentView()` 设置内容。列表页复用 `ListContentView`。每个栈项独立管理一个 [Presenter](app/src/main/java/com/roy/android/reader/base/BasePresenter.kt)，旋转屏幕时保留 Presenter，重建页面和视图。

页面通过 `presentActivity(SettingsActivity())` 直接打开新实例。宿主重建时，[ReaderRoutes](app/src/main/java/com/roy/android/reader/modules/main/ReaderRoutes.kt) 根据稳定的页面标识和参数重新创建页面。全文搜索通过页面栈回传阅读位置，文件选择和权限请求由宿主的 Activity Result API 处理。

`App.onCreate` 统一加载 `libreader.so`。新增的 C 或 C++ 文件加入 [CMakeLists.txt](lib_common/src/main/cpp/CMakeLists.txt) 中的 `reader` 目标。SQLiteDatabase、SQLiteStatement、SQLiteCursor、TransferServer 和 MyLogger 各自声明 JNI 方法，相关混淆规则在 [consumer-rules.pro](lib_common/consumer-rules.pro) 中维护。

Java 和 Kotlin 通过 [MyLogger](lib_common/src/main/java/com/roy/android/reader/common/util/MyLogger.java) 输出日志，与 C++ 共用 CMake 的 `LOGCAT_ENABLED` 开关。`App` 加载原生库后读取一次开关。Debug 默认开启，传入 CMake 参数 `-DLOGCAT_ENABLED=OFF` 可关闭。Release 始终关闭这套日志输出。

点书架右上角的三点菜单，选择「关于」查看当前版本。点作者邮箱可打开邮件应用并填好收件人，点 GitHub 地址可在浏览器中查看项目。进入「开源许可」后可按组件查看许可证名称和全文。SQLite 的版本、来源与校验信息见 [SOURCE.md](lib_common/src/main/cpp/third_party/sqlite/SOURCE.md)。

## 验收清单

<details>
<summary>展开手动测试项目</summary>

- 检查搜索框展开后是否渐变回主色，旋转屏幕后是否保留关键词。测试加号菜单展开和收起，以及列表与详情页之间的封面共享元素动画。
- 在详情页修改书名和作者，确认书架列表和「最近阅读」卡片同步更新。检查长作者名是否单行省略、空书名是否有提示。
- 切换应用语言和配色，检查重启后保留设置、四种语言下的显示，以及电子墨水屏模式下的动画降级。
- 在飞行模式下，分别导入 UTF-8、UTF-16、GB18030、Big5、无分章长文、100 MB 以上 TXT 和含图片及内部跳转的 EPUB。检查章节顺序、重复文件、无效文件、存储不足和中途取消。
- 在长章节的后半段添加书签，检查详情页目录和阅读抽屉是否选中同一章。切换上下章后，从书签返回并核对正文位置。
- 分别检查仿真、覆盖、平移、弧面、连续滚动和无动画模式。验证跨章、拖动撤销、横屏双页、自动翻页和音量键翻页。切换羊皮纸，检查状态栏和导航栏区域的纸纹与翻页阴影是否连续。
- 检查不同系统字号下的 A+ 和 A− 对齐。测试两页设置的滑动、目录抽屉开关、标签滑动、章节定位和长按标注。切换亮色、暗色、自定义纸张和护眼模式，检查状态栏图标及正文位置。
- 分别开启覆盖和滚屏，检查暂停、调速、切后台、恢复、跨短章节和书末停止。确认退出后恢复原来的手动翻页模式和音量键行为。
- 更改字号、旋转、切换主题和系统回收进程后，确认恢复到相同文本附近。尝试在导入、翻页和朗读过程中反复打开和退出页面。
- 验证搜索、笔记、书签、阅读统计、桌面组件和备份恢复。检查语音包缺失、通知权限拒绝、局域网权限拒绝和离开传书页后端口关闭。
- 以实际设备检查画面、无障碍字号、内存占用和帧耗时。电子墨水屏模式提供高对比度和减动画效果，未使用特定厂商的刷屏接口。

</details>
