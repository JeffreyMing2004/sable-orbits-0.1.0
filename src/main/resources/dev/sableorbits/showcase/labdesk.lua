-- Ground station for the single-player Flight Lab. All flight logic stays on board.
local up, down = 42601, 42602
local buttons = {
  ["1"]="status", ["2"]="ellipse", ["3"]="optical", ["4"]="infrared",
  ["5"]="ultraviolet", ["6"]="depth", ["8"]="reset"
}
local pending, timeout, retry, preview
local paper = colors.white
local accent = term.isColor() and colors.cyan or paper
local orange = term.isColor() and colors.orange or paper

local function line(y, message, color)
  term.setTextColor(color or paper)
  term.setCursorPos(1, y)
  term.clearLine()
  term.write(message:sub(1, 51))
end

local function menu(note)
  term.setBackgroundColor(colors.black)
  term.clear()
  line(1, "  SABLE ORBITS     /     FLIGHT LAB", accent)
  line(3, "  1   Read live instruments")
  line(4, "  2   Fly an inclined ellipse around Earth")
  line(5, "  3   Photograph Earth in visible light")
  line(6, "  4   Infrared           5   Ultraviolet")
  line(7, "  6   Depth map          7   Pulse local engine")
  line(8, "  8   Restore level circular orbit")
  line(9, "  9   Toggle half gravity for a test jump")
  line(10, "  0   Open shell and try hello or edit pulse", accent)
  line(12, note or "Press a number to begin.", orange)
  line(18, "  No link? Earth may be blocking the signal.")
  line(19, "  Retry with 1 or visit the satellite.")
end

local function ask(op)
  pending = tostring(math.random(1, 9999999))
  local ok = pcall(satcom.transmit, up, down, "lab " .. pending .. " " .. op)
  menu(ok and "  Waiting for " .. op .. "..." or "  Could not transmit.")
  timeout = os.startTimer(op == "status" and 4 or 32)
end

local function show(text)
  local code, data = text:match("^(%a+) (.+)$")
  if code == "status" then
    local mode, height, mass, charge, capacity, watts, light =
      data:match("^(%a+) ([%d.-]+) ([%d.]+) (%d+) (%d+) ([%d.]+) (%a+)$")
    if not light then return end
    menu("  Connected to satellite")
    line(14, "  " .. mode .. "   Altitude " .. height .. "   Mass " .. mass)
    line(15, "  Battery  " .. charge .. " / " .. capacity .. " J")
    line(16, "  Solar    " .. watts .. " W   " .. light, accent)
    if os.getComputerLabel() ~= "Lab linked" then os.setComputerLabel("Lab linked") end
  elseif code == "image" then
    local band, id, rows = data:match("^(%a+) (%d+) ([0-9a-f ]+)$")
    if not rows then return end
    preview = true
    term.clear()
    local y = 1
    for row in rows:gmatch("[0-9a-f]+") do
      if y > 18 or #row > 48 then break end
      term.setCursorPos(2, y)
      term.blit((" "):rep(#row), row, row)
      y = y + 1
    end
    line(19, "  " .. band .. " #" .. id .. "   Press any number for menu", accent)
    os.setComputerLabel("Lab photo")
  elseif code == "notice" or code == "error" then
    menu("  " .. data)
  end
end

satcom.open(down)
ask("status")
-- Retry the first read, since the satellite may still be starting.
retry = os.startTimer(1)
while true do
  local event, a, b, msg = os.pullEventRaw()
  if event == "terminate" or (event == "char" and a == "0") then break end
  if event == "char" and a:match("%d") then
    retry = nil
    if preview then
      preview = nil
      menu()
    elseif a == "7" or a == "9" then
      pending = nil
      menu(a == "7" and "  Local engine test" or "  Local gravity field")
      term.setCursorPos(3, 14)
      shell.run("rom/programs/orbits/" .. (a == "7" and "pulse" or "jump"))
    elseif buttons[a] then
      ask(buttons[a])
    end
  elseif event == "timer" and retry and a == retry and pending then
    retry = nil
    ask("status")
  elseif event == "timer" and a == timeout and pending then
    pending = nil
    menu("  No reply. Press 1 to retry.")
  elseif event == "satcom_message" and a == down and b == up and pending and type(msg) == "string" then
    local seq, payload = msg:match("^(%d+) (.+)$")
    if seq == pending then
      pending, retry = nil, nil
      show(payload)
    end
  end
end
satcom.close(down)
term.clear()
term.setCursorPos(1, 1)
term.setTextColor(colors.white)
print("Try hello, pulse or edit pulse.")
print("Run startup to return to Flight Lab.")
