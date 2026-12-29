-- 改成 "moon" 再运行
local target = "earth"
if not orbit.isOnboard() then
  print("请在卫星上运行")
  return
end

orbit.attitude("track", target)
print("正在转向 " .. target)
print("拍照请运行")
print("rom/programs/orbits/survey " .. target)
