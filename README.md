# 命令工具箱 CmdToolbox

把常用的 Android 诊断/审计命令做成一键导出的 App。点一下按钮，命令在后台跑完，结果写成 txt 存到 `Download/CmdToolbox/`，发给 Muse 就能解析成时间线。

包名：`io.github.zealler9560.cmdtoolbox`，需要 Root（KernelSU/Magisk）才能跑大部分命令。

## 功能

**行为审计**
- 使用记录 usagestats：哪个 App 哪个页面几点打开、停多久、解锁/锁屏事件
- 权限调用 appops：哪个 App 用过定位、相机、麦克风、通讯录
- 通知记录 notification：来过什么通知、被点开过没有
- 耗电记录 batterystats：每个 App 的耗电、唤醒、运行时长
- 流量记录 netstats：每个 App 的流量时段分布
- 定位记录 location：哪些 App 请求过定位

**应用盘点**
- 第三方应用列表（pm list packages -3）
- 单个应用详情：版本、权限、安装/更新时间（运行时填包名）

**系统与日志**
- 系统日志 logcat、内核日志 dmesg、系统属性 getprop

**存储空间**
- 空间占用排行（du）

每条命令还可以一键复制成 Termux 里能直接跑的文本；有一键全部导出；导出后可直接分享文件。

## 主题

两套界面风格可切换（顶部切换，自动记住）：谷歌 Material 3（紫色调、圆角填充按钮）和小米 Miuix（蓝色调、白卡片+分割线）。默认 Miuix。

## 使用

1. 装 APK，打开 App
2. 首次点导出会弹 Root 授权，给本应用授权（顶部会显示 Root 状态）
3. 导出的文件在 `Download/CmdToolbox/` 里

## 构建

无 Gradle，用 Android SDK build-tools 手工构建（aapt2 → javac → d8 → zipalign → apksigner）：

```bash
bash build.sh
```

需要 JDK 和 `~/android-sdk`（build-tools 35.0.0、platform android-35），签名用本地测试密钥。

## License

MIT
