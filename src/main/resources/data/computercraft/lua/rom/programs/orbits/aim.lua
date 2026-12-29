-- Change "earth" to "moon" and run again.
local target = "earth"
if not orbit.isOnboard() then
  print("Run this program on a satellite.")
  return
end

orbit.attitude("track", target)
print("Turning towards " .. target)
print("To take a picture, run this in the shell")
print("rom/programs/orbits/survey " .. target)
