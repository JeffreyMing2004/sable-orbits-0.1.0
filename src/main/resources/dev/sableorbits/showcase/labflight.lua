-- Demonstration receiver for the bundled single-player Flight Lab ONLY.
-- It accepts five fixed tasks plus snapshots, never Lua or arbitrary parameters.
-- Do not copy this public radio protocol to a shared server.
if not orbit.isOnboard() then error("Install this computer on the satellite") end
local up, down = 42601, 42602
local bands = {optical=true, infrared=true, ultraviolet=true, depth=true}
local function status()
  local s, p = orbit.telemetry(), orbit.power()
  return ("status %s %.1f %.1f %.0f %.0f %.1f %s"):format(
    s.mode, s.altitude, s.mass, p.charge, p.capacity, p.generated,
    p.eclipse and "SHADOW" or "SUN")
end

local function aligned()
  local s, earth = orbit.telemetry(), orbit.inspect("earth")
  local x = earth.position.x - s.position.x
  local y = earth.position.y - s.position.y
  local z = earth.position.z - s.position.z
  return x*s.forward.x + y*s.forward.y + z*s.forward.z > earth.distance * 0.997
end

local function picture(band)
  orbit.attitude("track", "earth")
  local limit = os.clock() + 18
  repeat sleep(0.25) until aligned() or os.clock() > limit
  if not aligned() then return "error Camera still turning" end
  local id = orbit.capture(band, 320, 180, 62)
  local info
  repeat
    sleep(0.2)
    info = orbit.photo(id)
  until info.progress == 100 or os.clock() > limit + 10
  if info.progress < 100 then return "error Exposure busy" end
  return "image " .. band .. " " .. id .. " " .. table.concat(info.preview, " ")
end

local function perform(op)
  if op == "status" then return status() end
  if op == "ellipse" then
    orbit.setOrbit("earth", 42, 0, 18, 0, 0.1)
    orbit.attitude("track", "earth")
    return "notice Orbit 42 / tilt 18 / tracking Earth"
  end
  if op == "reset" then
    orbit.setOrbit("earth", 32, 0)
    orbit.attitude("level")
    orbit.setAvoidance(true)
    return "notice Orbit 32 / level / avoidance on"
  end
  if bands[op] then return picture(op) end
end

satcom.open(up)
os.setComputerLabel("Lab satellite")
print("Flight Lab   |   Earth mission")
print("Hold Ctrl+T to stop the demonstration.")
print("In the shell try first, battery, aim.")
while true do
  local event, ch, reply, msg = os.pullEventRaw()
  if event == "terminate" then satcom.close(up) return end
  if event == "satcom_message" and ch == up and reply == down and type(msg) == "string" and #msg < 48 then
    local nonce, op = msg:match("^lab (%d+) (%a+)$")
    if nonce then
      local ok, response = pcall(perform, op)
      if not ok then
        printError(response)
        response = "error Command failed. Check battery or lens."
      end
      if response then
        print(op)
        pcall(satcom.transmit, down, up, nonce .. " " .. response)
      end
    end
  end
end
