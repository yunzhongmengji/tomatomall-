-- Atomic stock rollback script (compensating Redis stock on DB failure or order cancel)
-- KEYS[1]: stock:goods:{goodsId}
-- ARGV[1]: restore count (positive integer)
-- Return:
--   >= 0 : stock after rollback
--   -1   : stock key does not exist
local key = KEYS[1]
local restore = tonumber(ARGV[1])
if not restore or restore <= 0 then
    return -1
end

if redis.call('exists', key) == 1 then
    return redis.call('incrby', key, restore)
end

return -1
