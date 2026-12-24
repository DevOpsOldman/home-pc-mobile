# 功能管理（手机端）

Android 应用：经 NAS 查看工作站开关机状态、远程开机/关机，以及浏览共享盘文件。

## 版本

当前版本见 `app/build.gradle.kts` 的 `versionName`。应用可在配置页检查 GitHub Release 并下载安装。

### 1.1.1（versionCode 3）

- 在共享盘的当前目录点“上传文件”，通过 Android 系统选择器单选任意类型的文件。可修改中文文件名，也可继续使用“新建文本”。
- 文件分块上传，仅读取本次授权的文档。遇到同名文件会请求确认，取消时保留原文件。成功后自动刷新目录并显示字节数。
- 上传先写入同目录临时文件。安全覆盖需要 SFTP 服务器支持 `posix-rename@openssh.com`，启用该扩展时新建文件还需要 `hardlink@openssh.com`。缺少所需能力时会停止操作，网络中断可能留下临时文件。
- 从 1.1.0 升级时，请使用包名为 `com.homepc.manage` 且证书相同的 APK 覆盖安装。请勿卸载或清除应用数据，以保留私有配置。

## 构建

```bash
./gradlew assembleDebug
```

## 发布

打 `v主.次.修订` 标签，并在 Release 上传 `home-pc-mobile.apk`（仅安装包，不含本机配置）。

## 注意

本机配置（工作站、共享盘、私钥）只保存在手机应用私有目录，不要提交 `workstation.json`、`local.json`、密钥等文件。
