-- Change 5 to 10 to take ten readings.
if not orbit.isOnboard() then
  print("Run this program on a satellite.")
  return
end

for sample = 1, 5 do
  local power = orbit.power()
  print("Battery", power.charge, "of", power.capacity, "J")
  print("Solar", power.generated, "W")
  if power.eclipse then print("In shadow") end
  sleep(1)
end
