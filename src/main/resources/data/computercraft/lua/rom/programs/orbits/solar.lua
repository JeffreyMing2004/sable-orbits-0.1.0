-- 自制卫星每秒对准一次太阳。按 Ctrl+T 停止后保留最后的角度。
if not orbit.isOnboard() then
  print("请在自制卫星上运行")
  return
end
if orbit.panels().automatic then
  print("自然卫星自动追日")
  return
end

print("追日中  Ctrl+T 停止")
while true do
  orbit.panel("both", "sun")
  sleep(1)
  local p = orbit.power()
  print("发电", math.floor(p.generated), "W", p.eclipse and "遮光" or "日照")
end
