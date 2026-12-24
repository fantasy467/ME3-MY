# ME3 MY — 轻量图标包

一个轻量 Android 图标包应用。新适配的图标直接进本仓库。

- 应用名：ME3 MY
- 包名：`com.me3.icon`
- 体积：约 0.3 MB
- 视觉：浅蓝圆底 `#C1E8FF` + 墨色 `#374955`，自适应图标（background + tinted foreground + monochrome）
- 最低系统：Android 8.0（API 26）

## 目录结构

```
app/
  AndroidManifest.xml        应用清单 + 主流启动器的图标包 intent-filter
  java/com/me3/icon/MainActivity.java  极简单页：图标列表
  res/drawable-anydpi/<slug>.xml        每个应用的 adaptive-icon（背景色 + 前景 + monochrome）
  res/mipmap-xxxhdpi/<name>_foreground.webp  前景字形（无损 WebP）
  res/xml/appfilter.xml       ComponentInfo → drawable 映射
  res/xml/drawable.xml        图标名清单
  res/values/applist.xml      首页列表用的应用名 / slug 数组
  res/values/colors.xml       颜色（bg #C1E8FF / fg #374955）
  assets/appfilter.xml, assets/drawable.xml   与 res/xml 同内容，兼容读 assets 的启动器
tools/build.py               aapt2 + javac + d8 直接构建、签名、校验（不用 Gradle）
tools/aapt2_64               静态链接 aapt2 2.19
tools/android-framework.jar  aapt2 link 框架
.github/workflows/build.yml  GitHub Actions：手动触发编译并发布 Release
```

## 构建（GitHub Actions）

Actions → **Build & Release APK** → Run workflow：

| 输入 | 说明 |
| --- | --- |
| `version_code` | 必填，新 versionCode（需大于上一次） |
| `version_name` | 默认 `1.0.0` |
| `tag` / `title` / `notes` | 留空自动生成 |
| `publish` | 默认开；关闭只构建并上传 artifact，不发 Release |

产物挂在 Release 资产：`ME3_MY_c<version_code>.apk`。签名 keystore 在仓库 Secrets（`KEYSTORE_BASE64` / `KS_ALIAS` / `KS_PASS` / `KEY_PASS`）。

本地等价命令（需 Android SDK + JDK 17）：

```
KS_PATH=... KS_ALIAS=me3 KS_PASS=... KEY_PASS=... \
python3 tools/build.py --version-code 2 --version-name 1.1.0 --out dist
```

## 加新适配图标

1. 把图标资源拷进 `app/res`：`drawable-anydpi/<slug>.xml` + 依赖的 `mipmap-xxxhdpi/*_foreground.webp` 与 `colors.xml` 里的颜色
2. `appfilter.xml`、`assets/appfilter.xml` 加 `<item component="ComponentInfo{包名/活动}" drawable="<slug>" />`
3. `res/xml/drawable.xml`、`assets/drawable.xml` 加 `<item drawable="<slug>" />`
4. `res/values/applist.xml` 的 `app_labels` / `app_slugs` 各加一行
5. 推 main → 触发 workflow
