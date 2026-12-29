-- Attach an advanced-mode thruster to this computer.
-- The engine still needs power. Lava engines also need fuel.
local engine = peripheral.find("orbit_thruster")
if not engine then
  print("No thruster connected.")
  return
end

local state = engine.status()
print("Engine", state.id)
if not state.advanced then
  print("Enable advanced mode on the thruster first.")
  return
end

-- 30 percent for 20 ticks (one second). Then stop.
engine.pulse(30, 20)
sleep(0.25)
print("Output", engine.status().output, "%")
