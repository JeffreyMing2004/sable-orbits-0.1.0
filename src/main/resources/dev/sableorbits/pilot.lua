-- Each crew owns an editable copy. Stop the program and the jets
-- release within one second. Use convoy.fuel() to inspect all ports.
local function limit(x, max)
  return math.max(-max, math.min(max, x))
end

local function force(fix, axis)
  local positionError = fix.target[axis] - fix.position[axis]
  local correction = limit(positionError * 0.18, 1.5)
  local wanted = fix.targetVelocity[axis] + correction
  local acceleration = gain * (wanted - fix.velocity[axis])
  if avoid then
    acceleration = acceleration + fix.escape[axis] * 2.5
  end
  return limit(acceleration * fix.mass, 128)
end

local step = 0
while true do
  local fix = convoy.fix(avoid)
  convoy.burn(force(fix, "x"), force(fix, "y"), force(fix, "z"))
  if step % 10 == 0 then
    local fuel = convoy.fuel()
    term.clear()
    term.setCursorPos(1,1)
    print(fix.size .. " " .. fix.number .. " / " .. fix.primary)
    print(avoid and "Collision avoidance" or "Direct route")
    print("Reserve: " .. fuel.reserve .. " lava buckets")
    for side, engine in pairs(fuel) do
      if side ~= "reserve" then
        print(side, engine.id, engine.lava .. " mB", engine.power .. "%")
      end
    end
  end
  step = step + 1
  sleep(0.5)
end
