# WindowsAppIMEBack · 还我输入法

## 问题

Android 版 Windows App 把远程输入框标记为密码框，本机输入法无法正常组词、选词。

## 解决办法

安装并在 LSPosed 中启用模块，重启 Windows App。在「设置 → 常规」切换输入模式：

- **Unicode（关）**：在本机组词，确认后才把文字发到远程桌面。
- **Scancode（开）**：只发送键盘事件，可用远程 Windows 的输入法。

切换后重新连接远程桌面。
