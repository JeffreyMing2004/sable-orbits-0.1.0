-- engine [id-or-alias] [power] [ticks] [new-alias]
local name, power, ticks, alias = ...
for _, engine in ipairs({peripheral.find("orbit_thruster")}) do
  local s = engine.status()
  if not name then
    print(s.id, s.alias, s.rpm, s.lava, s.output)
  elseif name == s.id or name == s.alias then
    if alias then engine.setAlias(alias) end
    if power then engine.pulse(assert(tonumber(power)), tonumber(ticks) or 20) end
    return
  end
end
if name then error("No connected thruster with that name") end
