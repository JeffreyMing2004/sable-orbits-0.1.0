-- Run this on the satellite. Read once, print three values.
if not orbit.isOnboard() then
  print("Put this computer on a satellite first.")
  return
end

local data = orbit.telemetry()
print("Mode", data.mode)
print("Mass", data.mass)
print("Height above the target", data.altitude)
