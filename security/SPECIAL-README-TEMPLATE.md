# 特殊保护版说明

- 版本：{{VERSION}}
- versionCode：{{VERSION_CODE}}
- 基础版本：{{BASE_VERSION}}
- 构建时间：{{BUILD_DATE}}
- APK 文件名：LiujinRemote-{{VERSION}}.apk
- APK SHA-256：{{SHA256}}
- 映射文件：{{MAPPING_PATH}}

## 这个版本哪里特殊、哪里不一样

1. 这是基于普通版 {{BASE_VERSION}} 的**加固特殊版**。包名仍是 `com.liujin.remote`，签名、界面、动画和权限与普通版一致，可以直接覆盖安装。
2. 代码经过 **R8 混淆**：除了 Android 清单/布局 XML 需要按名字反射实例化的类，其余类名、方法名、字段名都会重命名，并进行树裁剪与优化，比普通版更难被反编译后直接读懂。
3. 启动时增加**安装包签名校验**：读取当前 APK 的签名，校验证书 SHA-256 是否等于项目发布证书。若签名不一致，会弹出“安装包校验失败”提示并退出，不会继续运行。该校验不需要权限、不联网、不读取用户数据。
4. 版本名多出 `-special` 后缀。安装后，资料卡和标题下方的版本号会显示成 `v{{VERSION}}`，和普通版可以一眼区分。
5. 其余界面、功能和权限范围与对应的普通版一致；特殊版只增加了混淆、保护和校验。

## 我怎么看懂和维护

- 原始源码仍在仓库的 `src/` 目录中，类和变量都是可读的，没有被源码级混淆。
- 混淆映射文件在：{{MAPPING_PATH}}
- 因为 AndroidManifest 和布局 XML 会按名称反射实例化以下类，所以它们的类名和构造函数保留原样：`MainActivity`、`CoverImageView`、`OutlinedTextView`、`LiquidGlassView`、`NavIndicatorView`、`NavWaveView`、`DepthIconView`。
- 其它类（例如 `AppInfo`、`EdgeToEdge`、`IntegrityGuard`）以及内部方法/字段会被 R8 重命名；把混淆后的堆栈或类名对照 mapping 文件，就能还原回原始名字。
- 映射文件里按 `原始类 -> 混淆类` 和 `原始方法 -> 混淆方法` 记录；排查时优先搜索原始类名即可。

## 文件

- APK：`LiujinRemote-{{VERSION}}.apk`
- 校验文件：`SHA256.txt`
- 本说明：`SPECIAL-README.md`
