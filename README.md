# WindowsAppIMEBack · 还我输入法

## 问题

Android 版 Windows App 把远程输入框标记为密码框，本机输入法无法正常组词、选词

远程桌面会话中的 Gboard 只提供英语／QWERTY，无法正常切换到中文拼音组词

## 已确认的证据
1、Android 输入法服务显示 Gboard 简体中文和 English (US) 均已启用，中文词库文件也存在
2、远程会话当前输入框的 packageName 为 com.microsoft.rdc.androidx，inputType 为 0xa0091，privateImeOptions 为 nm
3、APK 的 classes3.dex 中，com.microsoft.a3rdc.desktop.view.ForwardEditText 构造函数无条件执行 setInputType(0x000a0091)，随后执行 setPrivateImeOptions("nm")
4、0xa0091 包含 TYPE_CLASS_TEXT（0x1）、TYPE_TEXT_VARIATION_VISIBLE_PASSWORD（0x90）、TYPE_TEXT_FLAG_NO_SUGGESTIONS（0x80000）与 TYPE_TEXT_FLAG_MULTI_LINE（0x20000）
5、AppSettings.getScancodeEnabled() 实际读取 scancode_enabled_v2，默认 false；设置界面的 setScancodeEnabled() 也写入该键
6、旧键 scancode_enabled 不被上述 getter 使用，最初根据旧键 true 推断扫描码开关开启不准确
7、两项键均改为 false 并重启后，实际输入框仍为 0xa0091，问题仍存在

## 结论
直接可见的限制来自 Windows App 远程输入组件固定声明的 visiblePassword 输入类型，与扫描码开关独立
结合现场表现，这一输入类型导致 Gboard 使用受限的英语／QWERTY 键盘，是当前中文输入异常的主要原因判断
关闭扫描码开关不能改变该组件的固定 inputType，因此重启后也没有恢复

## 解决办法

安装并在 LSPosed 中启用模块，重启 Windows App。在「设置 → 常规」切换输入模式：

- **Unicode（关）**：在本机组词，确认后才把文字发到远程桌面。
- **Scancode（开）**：只发送键盘事件，可用远程 Windows 的输入法。

切换后重新连接远程桌面

## 构建

使用 JDK 25、Android SDK 37.2 和 Build Tools 37.0.0。根据所选版本，将 API 102 的 `classes.jar`（`LIBXPOSED_API_JAR`）或 Xposed API 82 的 JAR（`XPOSED_API_JAR`）提供给编译环境。运行 `./gradlew :app:assembleModernRelease` 或 `./gradlew :app:assembleLegacyRelease`，APK 位于 `app/build/outputs/apk/`。未签名 APK 不能直接安装；签名后的文件从 Releases 下载。

## GitHub Actions

Push 会编译两种 APK 并上传到 Artifacts。发版时，在主分支手动运行 **Build and release APKs**；默认只验签，打开 `publish` 才发布 Release。
