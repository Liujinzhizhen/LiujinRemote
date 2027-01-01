# 第三方组件与许可声明 / Third-Party Notices

本应用包含以下 Apache License 2.0 许可的第三方组件。完整许可见
[LICENSE-APACHE-2.0.txt](LICENSE-APACHE-2.0.txt)。

## 1. libadb.so（无线调试原生配对模块）

- 文件：`libs/arm64-v8a/libadb.so`、`libs/armeabi-v7a/libadb.so`、
  `libs/x86/libadb.so`、`libs/x86_64/libadb.so`
- 来源：Shevery 13.8.0.r28 安装包中的 `lib/<abi>/libadb.so`，未修改。
- 上游：HmnDev-Tech/Shevery（<https://github.com/HmnDev-Tech/shevery>），
  RikkaApps/Shizuku（<https://github.com/RikkaApps/Shizuku>）。
- 用途：在应用进程内提供 Android 无线调试配对所需的 TLS/SPAKE2 配对上下文。
- 许可：Apache License 2.0。

## 2. HiddenApiBypass 6.2

- 文件：`libs/hiddenapibypass-6.2.jar`（由 Maven Central 的
  `hiddenapibypass-6.2.aar` 中 `classes.jar` 提取）
- 作者：LSPosed / org.lsposed.hiddenapibypass
- 来源：<https://repo1.maven.org/maven2/org/lsposed/hiddenapibypass/hiddenapibypass/6.2/>
- 用途：仅在无线调试配对时豁免 `com.android.org.conscrypt` 包以调用系统 TLS
  会话导出接口；不用于绕过其他用户授权界面。
- 许可：Apache License 2.0。

## 3. 配对与无线 ADB 客户端实现

`AdbPairingClient`、`AdbWirelessClient`、`AdbMessage`、`AdbKey` 及
`ShizukuPairingService` 的配对/启动流程参考了 Shizuku 与 Shevery 管理器中的
公开协议实现（Apache License 2.0），针对本应用重新实现。`PairingContext`
是为了匹配 `libadb.so` 的 JNI 注册契约而保留的包装类。

本应用与上述项目的作者没有隶属或官方合作关系；组件版权归各自作者所有。
