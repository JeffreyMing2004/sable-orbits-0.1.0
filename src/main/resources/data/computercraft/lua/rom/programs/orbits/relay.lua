-- Put this computer on a second satellite with a clear view of both ends.
-- This forwards radio traffic. It does not run commands from other computers.
if not orbit.isOnboard() then
  print("请在卫星上运行 relay")
  return
end

local ok, err = pcall(satcom.relay, true)
if not ok then
  print(err)
  return
end

print("中继已开启  按 Q 停止")
local timer = os.startTimer(0)
while true do
  local event, key = os.pullEventRaw()
  if event == "terminate" or (event == "key" and key == keys.q) then break end
  if event == "timer" and key == timer then
    local link, battery = satcom.link(), orbit.power()
    print("地面", link.connected and "已连接" or "离线", "电量", math.floor(battery.percent) .. "%")
    timer = os.startTimer(5)
  end
end
satcom.relay(false)
print("中继已关闭")
