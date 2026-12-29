-- Place a gravity generator next to the computer. Run twice to turn it off.
local field = peripheral.find("orbit_gravity")
if not field then
  print("请连接重力产生器")
  return
end

local before = field.status()
if before.enabled then
  field.setEnabled(false)
  print("已关闭 " .. before.id)
else
  field.setMode("open")
  field.setRadius(6)
  field.setGravity(50)
  field.setEnabled(true)
  print("半重力已开启")
  print("停止飞行后试着跳跃")
end
