# 飞行课示例世界

[下载 Flight Lab 示例存档](../examples/Sable-Orbits-Flight-Lab.zip)

这个单人存档准备了一个主世界实验台和一台星载电脑。两端运行真正的 CC 程序。用主控台可以直接试飞、拍照、查看电量和测试推进器。只有示例存档会自动安装演示接收器，普通存档仍须自行编写星上授权逻辑。

## 安装与第一张照片

1. 在 Minecraft Java 1.21.1 的 NeoForge 实例中安装 Sable 2.0.6、Create 6.0.10、CC: Tweaked 1.123.0 和本版 Sable Orbits。CC: Sable 可选。
2. 将 ZIP 解压到这个实例的 `saves` 目录，检查 `saves/Sable Orbits Flight Lab/level.dat` 直接存在。先安装电脑模组再打开存档。
3. 在单人游戏中选择 **Sable Orbits Flight Lab**。第一次进入时会按固定种子 12619 生成太阳系、加载物理区块并布置实验台。这个过程可能会短暂停顿，请等两台电脑开机。地面主控收到卫星回应后会显示 `Connected to satellite`。
4. 沿蓝色地砖走到中间，右键电脑，按数字 **3**。卫星会先转向地球，再拍一幅 320×180 光学照片。收到的是小屏预览，按数字键返回菜单。

主控台用英文短句，便于普通 CC 字体显示。按键直接生效，无需回车。

| 按键 | 操作 |
| --- | --- |
| 1 | 请求遥测。查看轨道高度、质量、电池焦耳数与实时发电功率 |
| 2 | 飞入绕地倾斜椭圆，半长轴 42 格，倾角 18°，偏心率 0.1，持续跟踪地球 |
| 3、4、5、6 | 依次试拍光学、模拟红外、模拟紫外和深度图 |
| 7 | 启动台上的推进器一秒，观察喷气和实际输出 |
| 8 | 恢复半径 32 格的水平圆轨道、姿态调平和避障 |
| 9 | 切换半重力球。在地面关闭飞行后走到主控旁跳跃，再按一次关闭重力场 |
| 0 | 回到 CC 命令行。输入 `startup` 并回车可再次运行主控程序 |

如果按 1 提示 `No reply`，可能是天体遮挡了链路。等卫星绕到地球另一侧再按 1。长期离线时，用 `/sableorbit view satellite` 到卫星旁检查机身下方的电脑是否开启。返回实验台可用 `/execute in minecraft:overworld run tp @s 0 -60 3 180 0`。为了让练习可重复，世界采用创造模式、固定白天，示例程序的无线频道 42601 和 42602 使用明文，仅供单人练习。

## 从改一行开始

### 第一课　改名字

在地面主控按 0，依次运行下面三行，每次输完一行按回车。

```sh
hello
edit hello
hello
```

在编辑器里把第一处 `"Pilot"` 换成自己的英文名。按 Ctrl，选 Save 保存，再按 Ctrl 选 Exit 退出。第三行会打印新名字、电脑编号和电脑是否在卫星上。

### 第二课　调整推力

地面主控里输入 `edit pulse`，找到 `engine.pulse(30, 20)`。第一个数是百分比，第二个数是游戏刻。改为 `engine.pulse(50, 40)`，保存并退出，再运行 `pulse`。观察喷口持续约两秒。

### 第三课　看电量、跟踪月球

用 `/sableorbit view satellite` 找到卫星。右键机身下方的电脑，按住 Ctrl+T 停止教学接收器。依次运行 `first`、`battery`、`edit aim`。把 `"earth"` 改为 `"moon"`，保存后运行 `aim`。再用以下命令试拍。完成后运行 `startup` 恢复监听。

```sh
rom/programs/orbits/survey moon optical 640 360 45 moon.png
```

想试 6K 时，在星载电脑运行 `rom/programs/orbits/survey earth optical 6144 3456 62`。这次曝光需要约 2139 焦耳，处理时间会更长。默认只看预览，完整 PNG 仍可通过 `orbit.readPhoto` 分块读取，下一张照片会替换它。要直接存盘，先检查磁盘空间，再像上一条命令一样在末尾加文件名。

要在普通存档练习，也可以直接运行 `rom/programs/orbits/hello`、`rom/programs/orbits/pulse`、`rom/programs/orbits/jump`、`rom/programs/orbits/first`、`rom/programs/orbits/battery` 或 `rom/programs/orbits/aim`。ROM 只读，需要修改时先复制，例如 `copy rom/programs/orbits/first.lua mine.lua`，然后运行 `edit mine`。

### 第四课　组装自己的卫星

实验台左侧的木桶里有 13 个铁块、两台高级电脑和一把钻石镐。把铁块投入旁边的制造机，取出卫星物品，前往宇宙维度后右键释放。给新卫星装一台电脑，从 `rom/programs/orbits/first` 开始。它没有演示接收程序。继续阅读 [飞控 API 与远程通信](flight-computer.md)，编写自己的任务。

### 第五课　看看村民怎么飞

在游戏聊天框输入 `/sableorbit fleet` 查看本世界的飞船数量，再试 `/sableorbit fleet 1`、`/sableorbit fleet 2` 和 `/sableorbit fleet 3`。留意船上的电脑、推进器、生活区和耕地。比较不同大小的飞船如何设置航线和避障。使用 `/execute in minecraft:overworld run tp @s 0 -60 3 180 0` 回到地面主控台。

## 开发者复现

运行 `python3 tools/showcase/build_world.py` 可用 Python 3.10+ 标准库重建 ZIP。存档仅含生成设置和一次性初始化标记，不带玩家数据。模组检测到这个标记后只在首次启动设置站点，玩家修改过的电脑不会在重进时被覆盖。

用 JDK 21 运行下面的独立开发服测试。测试会解压同一个 ZIP，在只绑定本机的实验服启动两台真实 CC 电脑，依次测试遥测、拍照回传、椭圆轨道和恢复圆轨道，打印 `SHOWCASE_COMPLETE` 后停服。测试类不进入发布包。

```sh
bash gradlew --no-configuration-cache -Pcc -I tools/showcase/init.gradle runServer
```
