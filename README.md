# MP3 Player (Android)

本项目是一个仅供个人手机安装使用的本地音频播放器（不依赖第三方上架平台）。

## 已实现能力

1. 可添加多个根文件夹，递归扫描其全部子文件夹音频。
2. 每个子文件夹作为独立播放列表（显示文件夹名）。
3. 首页列表项右侧提供 `播放` + `查看列表(右箭头)` 两个操作。
4. 首页显示每个播放列表的最后播放时间。
5. 每个子文件夹写入 `.mp3player_state.json`，保存：
   - 最后播放曲目 URI
   - 最后播放位置
   - 播放模式（循环/随机/单曲）
   - 最后播放时间
6. 列表详情页支持按 `文件名/专辑/标题` 排序。
7. 播放页支持：
   - 上一曲 / 播放暂停 / 下一曲
   - 进度条拖动
   - 快退 10 秒 / 快进 10 秒
   - 循环/随机/单曲切换
8. 未实现 EQ、未显示封面（按你的要求）。
9. 使用 Material 3 DayNight 主题，自动适配白天/黑夜。
10. 后台播放通知、锁屏媒体控制、耳机按键控制（基于 MediaSessionService）。
11. 超大列表优化：
   - 分批扫描回填（边扫边显示）
   - 子文件夹增量签名（未变更目录跳过重建）
   - 音频元数据缓存（专辑/标题/时长缓存，避免重复解析）
12. 首次启动先请求文件夹，后续启动优先展示 SQLite 缓存播放列表，再后台刷新。
13. 自动刷新频率限制：默认一天最多自动刷新一次（新增文件夹会强制刷新）。
14. 忽略隐藏文件/目录（以 `.` 开头）。

## 主要代码入口

- `app/src/main/java/com/xi/mp3player/MainActivity.kt`
- `app/src/main/java/com/xi/mp3player/ui/PlayerApp.kt`
- `app/src/main/java/com/xi/mp3player/ui/AppViewModel.kt`
- `app/src/main/java/com/xi/mp3player/data/FolderScanner.kt`
- `app/src/main/java/com/xi/mp3player/player/PlayerController.kt`
- `app/src/main/java/com/xi/mp3player/player/PlaybackEngine.kt`
- `app/src/main/java/com/xi/mp3player/player/PlaybackService.kt`

## 本地构建

当前环境未安装 Java 运行时，无法在这里完成构建验证。你本机可按下列步骤直接运行：

1. 安装 JDK 17。
2. 使用 Android Studio 打开此目录 `/Users/xi/workspace/MP3Player`。
3. 等待 Gradle 同步（首次会下载 Gradle 与依赖）。
4. 连接手机并运行 `app` 模块（Debug）。

## 发布到 Google Play

发布签名与打包流程见：

- `RELEASE.md`

你只需要：

1. 维护 `key.properties`（本地，不入库）
2. 每次发版递增 `versionCode` / 更新 `versionName`
3. 执行 `./gradlew :app:bundleRelease` 并上传 AAB
