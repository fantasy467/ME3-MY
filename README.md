# ME3 MY — 轻量图标包

一个轻量 Android 图标包应用（Material 3 Expressive / Jetpack Compose）。

- 应用名：ME3 MY
- 包名：`com.me3.icon`
- 视觉：自适应图标（background + tinted foreground + monochrome）
- 最低系统：Android 8.0（API 26）
- UI：Jetpack Compose + `androidx.compose.material3:material3:1.5.0`（`MaterialExpressiveTheme` + `MotionScheme.expressive()`）
  - Android 12+ 动态取色；低版本使用 Material 3 基线 TonalSpot 配色
  - Edge-to-Edge，脚手架统一管理 WindowInsets
  - 图标来自 Google Fonts Material Symbols（Rounded, wght 400, opsz 24）

## 功能

- 图标包：`res/xml/appfilter.xml` + `drawable-anydpi/<slug>.xml` + 前景 WebP
- 内置应用适配核对：列出已安装的可启动应用（名称、包名、入口数、适配状态），支持搜索、筛选（全部 / 未适配 / 已适配）、排序
- 多选：长按或勾选进入多选，顶栏切换为已选数量 + 全选 / 清空 / 退出；底部悬浮工具栏提供「复制包名」「导出选中」
- 导入：选择 appfilter 样式 XML，合并其中 `ComponentInfo{...}` 作为额外适配参考
- 导出：生成 zip（`apps.json`、`appfilter_add.txt`、`icons/<pkg>.png`、`icons/<pkg>_circle.png`）

## 目录结构

```
app/
  build.gradle.kts
  src/main/AndroidManifest.xml
  src/main/java/com/me3/icon/
    MainActivity.kt        enableEdgeToEdge + setContent
    Theme.kt               Me3Theme（动态色 / 低版本基线配色，MotionScheme.expressive）
    Model.kt               AppItem / AppFilter / AppSort
    AppRepository.kt       应用列表、appfilter 解析、导出 zip
    Me3App.kt              全部 Compose 界面
  src/main/res/
    drawable/ic_*.xml      Material Symbols Rounded 图标（24dp）
    drawable-anydpi/       图标包 adaptive-icon
    mipmap-xxxhdpi/        图标包前景 WebP、启动图标前景
    mipmap-anydpi-v26/     启动图标
    xml/appfilter.xml      组件 → 图标映射
    xml/drawable.xml       图标名清单
    values/ strings/colors/themes
  src/main/assets/         appfilter.xml、drawable.xml（与 res/xml 同内容）
tools/static_checks.sh     静态门禁（无 material-icons-extended / SegmentedButton / 手绘 Path / 硬编码颜色等）
.github/workflows/build.yml  Gradle 构建 + lint + 静态检查 + 发布 Release
```

## 构建（GitHub Actions）

Actions → **Build & Release APK** → Run workflow：

| 输入 | 说明 |
| --- | --- |
| `version_code` | 必填，新 versionCode |
| `version_name` | 默认 `1.1.0` |
| `tag` / `title` / `notes` | 留空自动生成 |
| `publish` | 默认开；关闭只构建并上传 artifact，不发 Release |

流程：`gradle :app:assembleRelease :app:lintRelease` → `tools/static_checks.sh` → APK 挂到 Release（`ME3_MY_c<version_code>.apk`）。
签名 keystore 在仓库 Secrets（`KEYSTORE_BASE64` / `KS_ALIAS` / `KS_PASS` / `KEY_PASS`），构建时写到 `$RUNNER_TEMP/ks/me3.keystore`。

## 添加图标

1. 把图标资源拷进 `app/src/main/res`：`drawable-anydpi/<slug>.xml` + 依赖的 `mipmap-xxxhdpi/*_foreground.webp` 与 `values/colors.xml` 里的颜色
2. `res/xml/appfilter.xml`、`assets/appfilter.xml` 加 `<item component="ComponentInfo{包名/活动}" drawable="<slug>" />`
3. `res/xml/drawable.xml`、`assets/drawable.xml` 加 `<item drawable="<slug>" />`
4. 推 main → 触发 workflow
