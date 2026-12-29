-- Place a gravity generator next to the computer. Run twice to turn it off.
local field = peripheral.find("orbit_gravity")
if not field then
  print("No gravity generator connected.")
  return
end

local before = field.status()
if before.enabled then
  field.setEnabled(false)
  print("Field " .. before.id .. " off.")
else
  field.setMode("open")
  field.setRadius(6)
  field.setGravity(50)
  field.setEnabled(true)
  print("Half gravity! Stop flying and jump.")
end
