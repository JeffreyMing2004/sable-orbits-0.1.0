-- Change 5 to 10 to take ten readings.
if not orbit.isOnboard() then
  print("请在卫星上运行")
  return
end

for sample = 1, 5 do
  local power = orbit.power()
  print("电量", math.floor(power.charge), "/", power.capacity, "J")
  print("发电", math.floor(power.generated), "W")
  if power.eclipse then print("处于阴影中") end
  sleep(1)
end
