# 构建和核验

## 环境

本项目在Windows上直接调用Android SDK工具。已用Windows PowerShell 5.1和PowerShell 7验证构建。

| 工具 | 对应版本或文件 |
| --- | --- |
| Java | Java 21，确保`java`和`keytool`在PATH中 |
| Android SDK | Platform 36的`android.jar` |
| [Android SDK Build Tools](https://developer.android.com/tools/releases/build-tools) | 37.0，目录中应有`aapt2.exe`、`zipalign.exe`、`lib/d8.jar`和`lib/apksigner.jar` |
| [Eclipse ECJ](https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.39.0/) | `ecj-3.39.0.jar` |

构建时使用的ECJ文件SHA-256为`01f5a92ac19bb2b3bf85e295a68f2c73c264369109158b566ce9b490af982948`。

## 编译

在仓库根目录打开PowerShell。按实际安装位置调整三个路径。

```powershell
$Sdk = 'C:\Android\Sdk'
.\app\Build.ps1 -BuildTools "$Sdk\build-tools\37.0.0" -AndroidJar "$Sdk\platforms\android-36\android.jar" -Ecj 'C:\tools\ecj-3.39.0.jar'
Get-FileHash -Algorithm SHA256 .\build\Y700-5G.apk
```

首次运行在仓库根目录的`signing`下生成本地签名文件和口令。请将该目录视为敏感资料，妥善备份并限制本机访问。这些文件已列入`.gitignore`，不要上传到仓库或发布包。也可用`-Signing`指定其他本地目录。

输出为`build/Y700-5G.apk`。自编译版与发布版使用不同签名，无法直接互相覆盖。不要在没有备份原安装和偏好设置的情况下卸载旧版。

## 为自编译版准备USB启动器

1. 将`windows`整个目录复制到单独的工作位置，将构建出的`Y700-5G.apk`放在`启动5G开关.cmd`旁。
2. 自行核验新APK的签名和来源后，将副本中`tools/Y700.ps1`的`$expected`改为这份APK的完整SHA-256。不要去掉摘要校验。
3. 保持目录结构不变，按[使用说明](../windows/使用说明.txt)连接设备。启动器只接受一个已授权的TB324ZC连接及主用户环境。

## 源码入口

- [MainActivity](../app/src/MainActivity.java)与[NrTile](../app/src/NrTile.java)负责双卡页面和磁贴，切换请求由[Client](../app/src/Client.java)串行处理。
- [Radio](../app/src/Radio.java)动态解析卡槽对应的订阅，用当前用户配置计算目标掩码。在写入前检查订阅是否变化，随后用系统电话服务写入并回读。
- [ShizukuLink](../app/src/ShizukuLink.java)通过官方SDK请求用户授权和连接服务。[RadioUserService](../app/src/RadioUserService.java)仅接受本应用UID发来的指定操作。
- [Bridge](../app/src/Bridge.java)由USB启动器通过ADB启动。[LinkServer](../app/src/LinkServer.java)只监听本应用的UID状态，经[LinkProvider](../app/src/LinkProvider.java)传递Binder。编译用的`stubs`签名不会打包进APK。

## 第三方依赖

`app/libs`包含[Shizuku-API](https://github.com/RikkaApps/Shizuku-API)的四个13.1.5版组件，取自[Maven Central](https://repo.maven.apache.org/maven2/dev/rikka/shizuku/)上`dev.rikka.shizuku`对应AAR的`classes.jar`。其[MIT许可证](../app/assets/Shizuku-API-LICENSE.txt)随APK分发。Shizuku管理器由用户自行安装。

| 文件 | SHA-256 |
| --- | --- |
| aidl-13.1.5.jar | `584945c98f21b0c4e3ccdb74b51528f89852174c30bb2a4786c43a8ca456e496` |
| api-13.1.5.jar | `4315fcd853f487321548be5a997749fe43105fa29aaaa6f6e7a8cdc958a38357` |
| provider-13.1.5.jar | `35aee86b938cb8d06b315c9d73c30f41ec7cfdc10009a5de83733bc5c4db5051` |
| shared-13.1.5.jar | `8557b8c715d374f8da18e148ca5b971d1c7435e91447e6d4f7664403c7328760` |

## v1.2.1发布版校验

发布版APK的SHA-256为`076ce37f046c9d0719920088a1eb8d2db31b9f6943e8d0a113adf356f71c4334`。签名证书的SHA-256指纹为`2be08d28e6ac0d842062b4cdce0e7a4ee7241e8cfbb3dbe8f0b80b6628fd9364`。

在安装了Android SDK的电脑上可使用以下命令查看签名。

```powershell
java -jar "$Sdk\build-tools\37.0.0\lib\apksigner.jar" verify --verbose --print-certs .\Y700-5G.apk
```
