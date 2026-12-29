-- Set up a tilted ellipse, then report altitude and collision alerts.
local body, axis, inclination, e = ...
orbit.setOrbit(body or "earth", tonumber(axis) or 42, 0, tonumber(inclination) or 20, 0, tonumber(e) or 0.1)
orbit.attitude("track", body or "earth")
while true do
  local s = orbit.telemetry()
  print(("%.1f m  phase %.1f  flux %.2f"):format(s.altitude, s.phase, s.solarFlux))
  if s.hazard.id then print("Avoiding " .. s.hazard.id) end
  sleep(1)
end
