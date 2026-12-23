<p align="center"><a href="../README.md">English</a> · <a href="README.de.md">Deutsch</a> · <a href="README.fr.md">Français</a> · <a href="README.es.md">Español</a> · <a href="README.nl.md">Nederlands</a> · <b>简体中文</b></p>

<p align="center"><img src="icon.svg" width="96" alt=""></p>

<h1 align="center">USB Cam</h1>

<p align="center">使用连接在手机 USB 接口上的相机或摄像头：一个安卓应用，集画面预览、视频录制和相机遥控于一身。</p>

<p align="center">
<a href="https://github.com/ReyvanZA/android-usb-camera/releases/latest"><img src="https://img.shields.io/github/v/release/ReyvanZA/android-usb-camera?color=1B5E20" alt="下载最新版本"></a>
<img src="https://img.shields.io/badge/Android-8.0%2B-1B5E20" alt="Android 8.0+">
<a href="../LICENSE"><img src="https://img.shields.io/badge/GPL-3.0--or--later-1B5E20" alt="GPL-3.0-or-later"></a>
</p>

<p align="center"><a href="https://github.com/ReyvanZA/android-usb-camera/releases/latest"><b>下载最新版本</b></a></p>

![USB 视频摄像头](screenshots/main.webp)

| 调节 USB 视频摄像头的对比度 | 使用尼康 D70s 进行延时摄影 |
|---|---|
| ![调节 USB 视频摄像头的对比度](screenshots/adjust-zh.webp) | ![使用尼康 D70s 进行延时摄影](screenshots/remote-zh.webp) |
| **拍摄工具** | **显示网格线、水平仪和峰值对焦的延时摄影** |
| ![拍摄工具](screenshots/tools-zh.webp) | ![显示网格线、水平仪和峰值对焦的延时摄影](screenshots/aids-zh.webp) |

<sub>界面截图由应用自身的布局渲染而成。花朵和湖泊是插图，并非用本应用拍摄的照片。</sub>

> 本译文由机器翻译，未经母语人士校对。欢迎指正。如有出入，以英文版为准。

## 功能

### USB 视频摄像头
网络摄像头、采集卡、显微镜、内窥镜及其他 UVC 设备。

- 全屏预览，支持缩放、平移、旋转和镜像
- 以摄像头的最高分辨率拍照；可连拍 3 张或 5 张并保留最清晰的一张
- 录制 MP4 视频，可选择同时录制声音
- 曝光、对焦、白平衡、亮度、对比度、防频闪等均可调节，并为每个摄像头分别保存
- 自拍定时、延时摄影，以及有物体移动时自动拍照或录像
- 用音量键或蓝牙快门拍摄
- 网格线、水平仪、峰值对焦和过曝斑马纹
- 可在同一 Wi-Fi 网络中其他设备的浏览器里观看实时画面，或以小窗口显示在其他应用上方
- 可选择在照片中保存位置和日期

### 照相机遥控
尼康、佳能、索尼、富士以及其他支持 USB PTP 协议的相机。

- 在手机上更改快门速度、光圈、ISO、曝光补偿和白平衡
- 自拍定时、延时摄影、HDR 包围曝光、星轨、B 门和焦点堆叠
- 屏幕关闭后，长时间的拍摄程序仍会继续运行
- 每张新照片都会连同直方图显示在手机上，并可以 JPEG 或 JPEG 和 RAW 格式复制到手机
- 支持通过 USB 提供实时取景的相机可使用实时取景

USB Cam 通过 USB 直接与相机通信，因此即使手机厂商没有提供外接摄像头支持，也能使用。应用界面提供英语、德语、法语、西班牙语、荷兰语和简体中文。

## 支持哪些照相机
目前只测试过尼康 D70s。对其他品牌的支持已编写完成，但尚未测试，有待拥有相应相机的用户试用。非常欢迎反馈。

| 品牌 | 相机上应选择的 USB 模式 | 实时取景 | 已测试 |
|---|---|---|---|
| Nikon | PTP | 支持，未测试 | D70s |
| Canon EOS | 保持默认设置 | 支持，未测试 | 否 |
| Sony Alpha | PC Remote | 支持，未测试 | 否 |
| Fujifilm | USB tether shooting | 支持，未测试 | 否 |
| Panasonic Lumix | PC (Tether) | 支持，未测试 | 否 |
| Olympus / OM System | 连接时出现的电脑控制选项 | 支持，未测试 | 否 |
| Pentax / Ricoh | PTP | 否 | 否 |
| 其他 PTP 相机 | PTP | 否 | 否 |

## 所需条件
- 安卓 8.0 或更高版本的手机或平板电脑，并支持 USB 主机（OTG）功能
- USB OTG 转接头，或两端分别适配手机和相机的数据线
- USB 视频摄像头（UVC），或支持 PTP 的照相机

## 安装
1. 在手机上打开[最新版本](https://github.com/ReyvanZA/android-usb-camera/releases/latest)，下载 **Assets** 下的 `.apk` 文件。
2. 打开该文件。如果安卓系统提示，请允许浏览器或文件管理器安装应用。
3. Google Play 保护机制可能会提示该应用的开发者未知。您可以选择仍然安装。

更新时，直接安装新文件覆盖旧版本即可，设置和照片都会保留。如果安卓系统提示软件包冲突，请先卸载旧版本：照片和视频会保留，但应用设置会被重置。

## 快速入门
- **USB 视频摄像头：** 插入摄像头，在安卓系统询问 USB 访问权限时点按**确定**，画面随即出现。白色按钮拍照，红色按钮录制视频。
- **拍摄工具：** 点按右上角的秒表图标，可使用自拍定时、延时摄影、运动触发拍摄、在其他设备上显示、小窗口和画面辅助功能。
- **照相机：** 按照上方表格设置 USB 模式，打开相机电源并连接手机。应用会自动打开**相机遥控**界面。点按某项设置即可更改；点按程序按钮可设置延时摄影或其他连续拍摄。

如果相机没有响应，请关闭相机，等待 5 秒，重新开机后再次连接。

## 遇到问题？
打开**设置**（右上角的齿轮图标），点按靠近底部的**显示日志**。点按**刷新**，然后点按**分享**或**复制**，将日志附在[新的 issue](https://github.com/ReyvanZA/android-usb-camera/issues/new) 中，并说明您的操作和预期结果。日志为英文，不包含照片、账号或序列号。无需使用电脑。

## 更多信息
- [使用指南](GUIDE.md)（英文）：详细介绍每个按钮和设置
- [功能列表和代码结构](FEATURES.md)（英文）
- [从源代码构建](BUILDING.md)（英文）

## 许可证
版权所有 © 2026 ReyvanZA。USB Cam 是自由软件，采用 [GNU GPL v3.0 或更高版本](../LICENSE)许可。任何分发修改版的人都必须以相同的许可证公开其源代码，并在 README 和应用中保留以下署名：

> Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera

完整条款和第三方许可证请参阅 [NOTICE](../NOTICE)。
