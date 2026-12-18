# 功能管理（手机端）

Android 应用：经 NAS 查看工作站开关机状态、远程开机/关机，以及浏览共享盘文件。

## 版本

当前版本见 `app/build.gradle.kts` 的 `versionName`。应用可在配置页检查 GitHub Release 并下载安装。

## 构建

```bash
./gradlew assembleDebug
```

## 发布

打 `v主.次.修订` 标签，并在 Release 上传 `home-pc-mobile.apk`（仅安装包，不含本机配置）。

## 注意

本机配置（工作站、共享盘、私钥）只保存在手机应用私有目录，不要提交 `workstation.json`、`local.json`、密钥等文件。
