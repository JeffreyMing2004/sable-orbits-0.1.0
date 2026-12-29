-- ground <token> <action> [arguments...]  |  ground <token> download <id> <path>
-- Set orbits.modem true for a physical wireless modem instead of satcom.
local args = {...}
local key = assert(table.remove(args, 1), "Missing token")
local action = assert(table.remove(args, 1), "Missing action")
local ch, reply = settings.get("orbits.channel", 4815), 10000 + os.getComputerID() % 40000
local modem
if settings.get("orbits.modem", false) then
  modem = assert(peripheral.find("modem", function(_, m) return m.isWireless() end), "No wireless modem")
end
local radio = modem or satcom
local function request(op, ...)
  local id = tostring(math.random(1, 99999999))
  radio.transmit(ch, reply, table.concat({id, key, op, ...}, " "))
  local timer = os.startTimer(10)
  while true do
    local ev, a, b, c, d = os.pullEvent()
    if ev == "timer" and a == timer then error("No response or not authorized") end
    if (modem and ev == "modem_message") or (not modem and ev == "satcom_message") then
      if modem then a, b, c = b, c, d end
      if a == reply and b == ch and type(c) == "string" then
        local seq, status, data = c:match("^(%d+) (%w+) (.*)$")
        if seq == id then
          os.cancelTimer(timer)
          if status ~= "ok" then error(data) end
          return data
        end
      end
    end
  end
end
local function run()
  if action ~= "download" then print(request(action, table.unpack(args))) return end
  local id, path = assert(args[1]), shell.resolve(assert(args[2], "Missing output path"))
  local info = assert(textutils.unserialize(request("photo", id)))
  assert(info.progress == 100, "Still exposing")
  assert(not fs.exists(path), "File exists")
  local free = fs.getFreeSpace(fs.getDir(path))
  assert(free == "unlimited" or free >= info.bytes, "Not enough disk space")
  local out = assert(fs.open(path, "wb"))
  local ok, err = pcall(function()
    for i = 1, info.chunks do out.write(request("chunk", id, i)) end
  end)
  out.close()
  if not ok or fs.getSize(path) ~= info.bytes then fs.delete(path) error(err or "Incomplete transfer") end
  print("Saved " .. path)
end
radio.open(reply)
local ok, err = pcall(run)
radio.close(reply)
if not ok then error(err) end
