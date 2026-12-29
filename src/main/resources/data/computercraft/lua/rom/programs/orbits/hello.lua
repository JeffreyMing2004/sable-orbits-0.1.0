-- 以 -- 开头的是注释
-- 把 "Pilot" 改成你的名字
local name = "Pilot"
print("你好 " .. name)
print("电脑编号", os.getComputerID())
print("在卫星上", orbit.isOnboard() and "是" or "否")
