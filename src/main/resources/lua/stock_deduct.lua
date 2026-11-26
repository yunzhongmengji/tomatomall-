-- Atomic stock pre-deduction script
-- KEYS[1]: stock:goods:{goodsId}
-- ARGV[1]: deduct count (positive integer)
-- Return:
--   >= 0 : remaining stock after deduction
--   -1   : insufficient stock
--   -2   : stock key not initialized (not warmed up)
local key = KEYS[1]
local deduct = tonumber(ARGV[1])
if not deduct or deduct <= 0 then
    return -1
end

local current = redis.call('get', key)
if not current then
    return -2
end

local stock = tonumber(current)
if not stock or stock < deduct then
    return -1
end

return redis.call('decrby', key, deduct)
