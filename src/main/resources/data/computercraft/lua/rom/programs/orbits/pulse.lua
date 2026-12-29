-- Attach an advanced-mode thruster to this computer.
-- The engine still needs power. Lava engines also need fuel.
local engine = peripheral.find("orbit_thruster")
if not engine then
  print("请连接推进器")
  return
end

local state = engine.status()
local column = term.getCursorPos()
print("推进器 " .. state.id)
term.setCursorPos(column, select(2, term.getCursorPos()))
if not state.advanced then
  print("请先开启高级模式")
  return
end

-- 30 percent for 20 ticks (one second). Then stop.
engine.pulse(30, 20)
sleep(0.25)
print("输出   " .. engine.status().output .. "%")
