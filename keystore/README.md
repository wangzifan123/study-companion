# 固定 debug 签名
- `peixue-debug.keystore`：项目专用 debug 签名密钥（storePassword / keyPassword = `android`，alias = `androiddebugkey`）。
- 用途：让 GitHub Actions、云电脑和本机构建的 debug APK 使用同一签名，`adb install -r` 可直接覆盖安装。
- 仅用于 debug 构建，请勿用于正式发布。
