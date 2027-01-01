# 代码保护与校验说明

本目录保存特殊保护版的构建规则、映射文件和说明。

## 普通版与特殊版

- 普通版：`build.ps1` 使用 D8 编译，不混淆，方便调试；源码保持可读。
- 特殊保护版：`build.ps1 -Special` 使用 R8 混淆并开启校验。
  - 版本名为 `基础版本号-special`，versionCode 与普通版基础版本相同。
  - APK 归档到 `D:\特殊自创软\<版本号>\`，每个版本一个文件夹。
  - 每个归档文件夹内有 `SPECIAL-README.md`（这个版本哪里特殊）和 `SHA256.txt`。

## R8 混淆

- R8 由 Android build-tools 自带的 `lib\d8.jar` 提供：
  `com.android.tools.r8.R8`。
- 保留规则：`security/r8-keep.pro`。
- 必须保留类名的原因：
  - `MainActivity`：AndroidManifest 启动入口。
  - `CoverImageView`、`OutlinedTextView`、`LiquidGlassView`、`NavIndicatorView`、`NavWaveView`、`DepthIconView`：layout XML 按类名反射创建。
- 仅保留上述类的类名和 XML 构造函数；其它逻辑允许 R8 重命名、裁剪与优化。
- 保留 `SourceFile`、`LineNumberTable`，便于结合 mapping 文件看懂堆栈。
- 每次特殊版构建的映射文件保存为：
  `security/mapping/<版本号>-special.txt`。
  该映射文件只保存在工程目录，不放进 APK 文件夹。

## 运行时校验

`src/com/liujin/remote/IntegrityGuard.java` 在 `MainActivity.onCreate` 的最前面执行：

1. 读取当前安装包的签名信息（API 28+ 用 `GET_SIGNING_CERTIFICATES`，API 24–27 用 `GET_SIGNATURES`）。
2. 计算签名证书 DER 字节的 SHA-256，与项目发布证书
   `a0ff52ee62e0d37f9c28f5c73d5d6b43d15e6664d8fc4670f260ee459bdfcf8e` 比较。
3. 拒绝 debuggable 包。
4. 任何一步失败：Toast 提示并 `finish()`，不进入页面。

校验只做本地检查，不需要权限、网络或存储访问。它可以检测“被改成其他签名/二次打包”的安装包；不能抵御对 APK 验证逻辑本身的彻底重写，这一点在定位上属于常规的客户端完整性校验。

## 构建

普通版：

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "D:\ai工作区\LiujinRemote\build.ps1"
```

特殊保护版：

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "D:\ai工作区\LiujinRemote\build.ps1" -Special
```

注意：修改版本时仍要同步维护 `build.ps1`、`AppInfo.java`、`activity_main.xml`。特殊版的版本名后缀由构建脚本自动添加，源代码中仍是基础版本。
