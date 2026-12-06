# PicNote

一款本地优先的 Android 图片便签应用：用文字记录想法，并为每条便签附上相册或相机拍摄的图片。

## 功能

- **文字便签**：创建、编辑、删除便签，内容保存在本地 SQLite 数据库中。
- **图片附件**：可从系统相册选择图片，或调用相机拍照；图片保存在应用私有存储目录，不会上传到任何服务器。
- **草稿自动保存**：编辑时自动保存草稿；下次点击「新建便签」会询问是否载入草稿继续编辑，也可放弃草稿。
- **回收站**：删除的便签进入回收站，支持点击还原、长按永久删除、一键清空；超过 30 天自动清理。
- **橙色便签图标**：应用图标为橙色 BQ 便签造型，包含自适应图标（`mipmap-anydpi-v26`）与前景/背景 drawable 资源。
- **检索与管理**：支持按关键字搜索便签，按时间等条件排序，并按标签/类型筛选。
- **完全离线**：不需要账号、不依赖网络服务，数据仅留在设备本地。

## 构建方式

- JDK 17
- Android SDK Platform 34（compileSdk / targetSdk 34，minSdk 23）
- Gradle 8.2.1（Android Gradle Plugin 8.2.2，Kotlin 1.9.22）

使用 Android Studio 打开项目根目录，等待 Gradle 同步完成后即可直接运行或打包。命令行也可在项目根目录执行 `./gradlew assembleDebug`（Windows 使用 `gradlew.bat assembleDebug`）。

## 签名说明

- 密钥库（`.jks`）和 `keystore.properties` 均**不入库**，`*.jks` 已被 `.gitignore` 排除，避免私钥泄露。
- 需要构建 release 包时，请自行生成密钥库，或在项目根目录放置 `keystore.properties` 并填写 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`。
- 密码**不要写入明文配置文件**，也不要提交到版本库；建议通过本地环境变量或 CI 密钥管理注入。
- 未提供签名配置时，release 构建将使用未签名配置；debug 构建不受影响。

## Gradle Wrapper

`gradle/wrapper/gradle-wrapper.jar`、`gradlew` 和 `gradlew.bat` 均已随源码入库，检出后可直接构建。若需升级 Wrapper，请在项目根目录执行：

```bash
gradle wrapper --gradle-version 8.2.1
```

## 技术栈

Kotlin + Android View 体系 + RecyclerView + ViewBinding + SQLiteOpenHelper，无第三方后端依赖。
