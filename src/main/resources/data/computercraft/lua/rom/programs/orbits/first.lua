-- Run this on the satellite. Read once, print three values.
if not orbit.isOnboard() then
  print("请先把电脑装到卫星上")
  return
end

local data = orbit.telemetry()
print("模式", data.mode == "orbit" and "绕行" or data.mode)
print("质量", data.mass)
print("轨道高度", data.altitude)
if orbit.power().manufactured then
  print("追日请运行")
  print("rom/programs/orbits/solar")
end
