# 卫星飞控与 CC 电脑

支持 Minecraft 1.21.1 NeoForge。普通玩家无需安装电脑模组。要编程，请两端安装 CC: Tweaked，联测版本为 1.123.0。可选装 CC: Sable 1.3.4，继续使用它的 `sublevel` 等 API。本模组只注册 `orbit`、`satcom` 和 `orbit_thruster`。

## 第一次拍摄

1. 用 `/sableorbit view satellite` 找到人造卫星。潜行放置 CC 电脑，让它和卫星属于同一 Sable 刚体。建议装在机身后方，前面的浅蓝色小窗是镜头。
2. 在电脑的 Lua 交互环境输入 `orbit.isOnboard()`，应返回 `true`。退出 Lua，在 shell 运行下面的第一条命令。程序转动机身跟踪地球并在屏幕显示预览。
3. 第二条命令拍摄 6K 图像。末尾可追加保存路径，如 `/disk/earth.png`。不填路径也会留下最近一次拍摄，可从地面按编号下载。

```sh
rom/programs/orbits/survey earth optical
rom/programs/orbits/survey earth infrared 6144 3456 60
rom/programs/orbits/mission earth 42 20 0.1
```

`mission` 会设定倾斜椭圆轨道并打印高度、相位、太阳辐照度和避障警报。结束脚本后轨道仍有效。原版风格右键面板的「应用」随时可以恢复水平圆轨道、自动避障和调平。

## 从主世界或其他维度遥控

**默认没有无线指令处理程序。** 地面电脑不能调用卫星飞控。只有装在卫星上的电脑才能读传感器、控制任务、读取照片。玩家必须在星上编写 Lua 接收逻辑，也可以用下面的示例作为起点。收发两端都要开机且所在区块保持运行。地面不需要加载整个宇宙。

先在卫星电脑运行 `edit /uplink.lua`，自己编写允许哪些数据和指令通过的函数。例如下面的实验设置仅放行状态、跟踪和拍照相关请求。把示例口令换成自己的无空格字符串。

```lua
local allowed = { status=true, track=true, capture=true, photo=true, chunk=true }
return function(channel, reply, token, action, args, link)
  return channel == 4815 and token == "change-me" and allowed[action] == true
end
```

在星上运行 `rom/programs/orbits/onboard 4815`。按住 Ctrl+T 可停止接收。之后在地面电脑依次运行以下命令。跟踪需要几秒钟，拍照返回编号。把示例中的 1 替换成该编号，等进度到 100 后再下载。

```sh
rom/programs/orbits/ground change-me status
rom/programs/orbits/ground change-me track earth
rom/programs/orbits/ground change-me capture optical 6144 3456 60
rom/programs/orbits/ground change-me photo 1
rom/programs/orbits/ground change-me download 1 earth.png
```

- 内建链路无需外设。在地面电脑接上 CC 无线调制解调器并运行 `set orbits.modem true` 可切换至无线模式。卫星自带跨维度收发器，普通无线调制解调器也能与它通信。自定义频道时地面运行 `set orbits.channel 4815`。
- 示例协议用明文广播。频道、口令和回复编号不能防窃听、伪造或重放。只在可信环境使用，避免包含敏感数据。飞行动作默认未获上述示例授权。按需在星上扩展白名单、限定目标和参数，或自行编写完整协议。永远不要执行来自无线电的代码。
- 接收程序另有 `inspect <名称>`、`orbit <名称> <半长轴> [相位 倾角 升交点 偏心率]`、`meet <目标> [速度]`、`impact <目标> [速度]`、`resume`。允许前先评估风险。撞击可能损伤玩家建筑。星上电脑可直接编写任务，不必使用无线电。
- PNG 大小取决于画面，6K 可能超过 CC 默认存储空间。先查 `bytes`，准备足够容量或用自己的程序逐块处理。下载时请勿拍摄新图。

## Lua 接口

角度用度，时间用模拟秒，速度用格/秒，推力用 N。向量返回 `{x=...,y=...,z=...}`，坐标和方向均为宇宙维度世界坐标。名称可填 `earth`、`moon`、`sun` 等唯一标识，冰环、小行星带及玩家刚体用 UUID。

| 星上接口 | 行为 |
| --- | --- |
| `orbit.isOnboard()` | 所有电脑可查询本机是否在卫星上。其余飞控接口每次都校验位置 |
| `orbit.telemetry()` | 返回位置、速度、质量、角速度 spin、前向 forward、上方 up、引力加速度 gravity、推力 force、喷口位掩码 jets、航态和轨道参数 |
| `orbit.history()` | 飞行记录仪，每秒一行，保存最近两分钟的位置、速度、质量、太阳辐照度、任务、喷口和避障状态，重启清空 |
| `orbit.scan(range=512, offset=0)` | 每页最多 64 个目标，含休眠小行星与加载中的玩家刚体。下一页将 offset 增加 64 |
| `orbit.inspect(name)` | 目标的 id、type、position、velocity、mass、radius 和 distance |
| `orbit.setOrbit(name, a, phase=0, inclination=0, node=0, e=0)` | 自然天体绕行，整数半长轴最大 512，偏心率 0 至 0.85，近心点须留出空间。倾角 180 度可逆行 |
| `orbit.fly("rendezvous", name, speed=12)` | 接近并匹配目标速度，在包围球外留出余量 |
| `orbit.fly("impact", name, speed=12)` | 持续追击目标，忽略对该目标的避障。其他障碍仍会触发修正。可指定另一个刚体的 UUID |
| `orbit.fly("waypoint", x,y,z, speed=12)` | 前往世界坐标并刹停。上述速度上限均为 48 |
| `orbit.fly("velocity", x,y,z)` | 跟随世界速度向量，模长最大 48 |
| `orbit.fly("burn", fx,fy,fz, seconds)` | 施加有界世界推力 0.05 至 60 秒，结束回到已设轨道 |
| `orbit.fly("localBurn", fx,fy,fz, seconds)` | 与 burn 相同，改用机身局部坐标。沿 +Z 施力会点燃正面喷口 |
| `orbit.fly("hold")`、`orbit.fly("coast")`、`orbit.fly("orbit")` | 定点、滑行、恢复绕轨。滑行时避障仍可介入 |
| `orbit.setAvoidance(enabled)` | 允许或禁止默认避障 |
| `orbit.attitude("level")`、`"damp"`、`"free"` | 自动调平并消旋、仅消旋、放开姿态控制 |
| `orbit.attitude("rate", x,y,z)` | 跟随机身坐标系角速度，模长最大 1 弧度/秒 |
| `orbit.attitude("track", name)`、`orbit.attitude("point", x,y,z)` | 持续跟踪目标或让机头朝向世界方向向量。镜头沿机身局部 −Z 轴 |
| `orbit.capture(band="optical", w=640, h=360, fov=60)` | 异步拍摄，返回编号。宽 1 至 6144，高 1 至 3456，水平视场 1 至 150 度 |
| `orbit.photo(id)` | 返回 tick、band、width、height、fov、progress、bytes、chunks 与 preview。预览为最多 48×18 的 term.blit 背景色行 |
| `orbit.readPhoto(id, i)` | 从 1 到 chunks 顺序读取 PNG 二进制串，每块至多 12288 字节。仅保留最近一张，重启丢失 |

`telemetry().hazard` 空表表示未发现风险，否则含 id、seconds、clearance 和 escape。太阳方向向量 sun 指向太阳中心。solarFlux 是以 1 AU 为单位的相对辐照度，采用简化遮挡估计。altitude 是相对母星包围球的高度。jets 的低六位依次是下、上、北、南、西、东。tick 为当前时刻，sampleTick 为最近一次导航采样。

相机在服务端按曝光时的天体姿态、贴图、方块碎片和太阳光照计算，后台分条渲染。光学 `optical`、模拟热红外 `infrared`、模拟紫外反射 `ultraviolet` 和对数距离 `depth` 均输出 RGB PNG。红外与紫外使用光照和表面颜色估算。休眠岩石和玩家刚体采用简化外形，画面不包含生物、粒子、玩家皮肤和客户端光影。每颗卫星只有一个拍摄槽，繁忙时拒绝新任务，最短间隔 20 刻。

### 收发器

- `satcom.open(channel)` 和 `satcom.close(channel)` 订阅或关闭频道，可同时开 16 个，频道范围 0 至 65535。
- `satcom.transmit(channel, replyChannel, message)` 发送至另一端。消息为最多 16384 字节的字符串。地面之间不互通，卫星的下行同时广播给 CC 无线调制解调器。
- `local event, ch, reply, message, link = os.pullEvent("satcom_message")`。link 为 `"link"` 或 `"modem"`。使用物理调制解调器时照常处理 CC 的 `modem_message`。复杂结构可自行序列化。
- 最小星上示例只回传质量，不接受操作。

```lua
satcom.open(42)
while true do
  local _, channel, reply, msg = os.pullEvent("satcom_message")
  if channel == 42 and msg == "mass?" then
    satcom.transmit(reply, 42, tostring(orbit.telemetry().mass))
  end
end
```

### 玩家推进器

右键熔岩或创造推进器，底部按钮显示短 ID。启用高级模式才可写入。切换模式将油门归零。电脑可直接相邻或用 CC 有线网络连接，按 ID 或别名选择已连接设备。没有全服远程寻址权限。

```lua
local engine = assert(peripheral.find("orbit_thruster"))
print(textutils.serialize(engine.status()))
engine.setAlias("port")
engine.setThrottle(40, true) -- true 在安装点施力，false 在质心施力
engine.pulse(75, 20)         -- 20 刻后归零
```

`status()` 返回 id、alias、advanced、creative、rpm、lava、power、output、force、localThrust 和 nozzle。油门范围为 0 到 100，脉冲持续 1 到 1200 刻，`stop()` 立即请求停机。持续油门保存至存档，定时脉冲重载后自动停止。实际输出仍需动力和燃料。短 ID 以 # 开头。别名跨维度唯一，统一转小写，字母开头，最多 24 个英文字母、数字、下划线或连字符，传空串释放。运行 `rom/programs/orbits/engine` 列出接入设备，`rom/programs/orbits/engine port 25 10` 运行短脉冲。

### 控制周期与限制

内置 Cobalt 解释器只运行模组自带的 [autopilot.lua](../src/main/resources/dev/sableorbits/autopilot.lua)，每四刻根据导航采样决定任务、接近速度、避让力度和姿态控制。玩家程序运行在 CC 自身的 Lua 环境中。Java 负责逐物理步施力、传感器计算和图像处理。系统按加装后的质量限推，避障用四秒相对直线预测和包围球，不能保证避开高速、突发或密集碰撞。轨道保存到存档，临时任务、姿态和避障覆盖重启后恢复默认。
