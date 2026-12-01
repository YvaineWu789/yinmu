# 隐幕

隐幕是一款安卓系统的字幕遮挡工具。它在视频 App 上方显示可移动、可缩放的遮挡条，适合想看视频练习听力或暂时遮住画面内中文字幕的用户。应用可离线运行。

## 下载安装

**[点击下载隐幕 v2.0 APK](https://github.com/YvaineWu789/yinmu/releases/download/v2.0/yinmu-v2.0-debug.apk)**

适用于 Android 7.0 及以上设备，当前提供 debug 测试安装包。用手机打开链接，下载后点击 APK 文件，按系统提示允许本次安装即可。

[查看 v2.0 发布说明](https://github.com/YvaineWu789/yinmu/releases/tag/v2.0)

## 使用方法

1. 打开隐幕，点「打开悬浮窗」。首次使用时，根据系统提示开启「允许在其他应用上层显示」，然后返回。
2. 切到视频 App。轻点遮挡条打开编辑控件，拖动中间移动位置，拖动四角的小圆点调整大小。靠近屏幕中线时会自动居中。
3. 再点中间收起控件，或点右上方「×」关闭遮挡条。隐幕首页也可以关闭悬浮窗。

隐幕会分别保存横屏和竖屏下的遮挡条位置及尺寸。系统支持窗口模糊时优先使用模糊，使用纯色遮挡时可以在首页更换颜色。

## 从源码构建

- 运行要求为 Android 7.0（API 24）或更新版本。
- 项目使用 Kotlin、Jetpack Compose 和 Gradle Wrapper。使用支持 Android Gradle Plugin 9.1 的 Android Studio，安装 Android SDK 36.1，并准备 JDK 21。
- 在 Android Studio 打开仓库根目录，同步 Gradle 后运行 `app`。也可在终端执行 `./gradlew :app:assembleDebug :app:testDebugUnitTest`，Windows 使用 `gradlew.bat`。
- 调试 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。首次构建可能需要下载 SDK 或 Gradle 依赖。

## 版本迭代

V1 需要先选取截图，在图片上调整遮挡框。试用后补上了横屏定位修正、更细的遮挡条和居中吸附。V2 将编辑移到实际播放画面，加入按屏幕方向保存位置和大小，并同步更新了应用内图文教程。

## 反馈

欢迎提交 Issue。反馈时可以附上 Android 版本、机型、横屏或竖屏，以及能复现问题的操作步骤。

## 许可证

本项目采用 [MIT License](LICENSE)。
