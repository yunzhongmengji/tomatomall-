# Tomatomall 线上书城后端系统

Tomatomall 是一款面向高并发读写与秒杀抢购场景设计的线上书城后端系统，基于 **Spring Boot 2.7 + MyBatis + Spring Security + Redis + Caffeine + RocketMQ** 构建，聚焦无状态安全认证、多级缓存加速、高并发防超卖与超时订单自动关单四大核心工程能力。

---

## 核心架构与技术亮点

### 1. 无状态认证与 RBAC 安全体系
- **Spring Security + JWT + Redis 双 Token**：关闭 Session（`STATELESS`），登录签发短效 `AccessToken`（30 分钟）与长效 `RefreshToken`（7 天，存入 Redis 绑定用户 ID）。
- **无感续签与强制登出**：提供 `POST /api/v1/auth/refresh` 校验 Redis 中 `RefreshToken` 签发新令牌；登出时删除 `RefreshToken` 并将当前未过期 `AccessToken` 按剩余有效期写入 Redis 黑名单。
- **密码安全与 RBAC 鉴权**：统一使用 `BCryptPasswordEncoder` 加密存储密码；自定义 `JwtAuthenticationFilter` 解析角色权限（`ROLE_USER` / `ROLE_ADMIN`）并注入 `SecurityContext`，管理端全量使用 `@PreAuthorize("hasRole('ADMIN')")` 鉴权。

### 2. Caffeine + Redis 多级缓存与一致性同步
- **L1 -> L2 -> MySQL 分层读链路**：商品详情与首页推荐图书查询依次命中 L1 本地缓存（Caffeine，最大容量 1000，写入 5 分钟过期）-> L2 分布式缓存（Redis JSON 序列化）-> MySQL，回源后逐级回填。
- **防穿透 / 防雪崩 / 防击穿**：
  - 不存在的图书 ID 写入短 TTL（120s）空值哨兵对象 `NullCacheValue`，拦截缓存穿透。
  - Redis 基础 TTL（30 分钟）叠加 `0~5 分钟` 随机抖动，防止缓存雪崩。
  - 热点回源采用 Redis `SETNX` 分布式互斥锁 + Double-Check，配合 `lua/unlock.lua` 原子释放，防止并发击穿 DB。
- **Pub/Sub 跨节点一致性与监控**：图书信息修改、上下架或首页配置变更时采用“先更新 MySQL -> 删除 Redis -> 发布 Redis Pub/Sub 失效消息”，订阅端即时清理本地 Caffeine；内置 `/actuator/cacheStats` 实时统计 L1/L2 命中率。

### 3. 高并发防超卖与防重下单
- **库存预热**：管理端提供 `POST /manage-api/v1/goods/stock/warmup`，将热销/秒杀图书库存同步预热至 Redis（`stock:goods:{goodsId}`）。
- **Redis + Lua 原子预扣**：下单先执行 `resources/lua/stock_deduct.lua` 原子校验并扣减 Redis 库存，库存不足直接快速失败，不打到 MySQL。
- **MySQL 乐观锁兜底与补偿回滚**：落库执行单品乐观锁扣减（`WHERE goods_id = ? AND stock_num >= ? AND goods_sell_status = 0`）；若 DB 更新失败或事务异常回滚，自动执行 `resources/lua/stock_rollback.lua` 补偿回滚 Redis 预扣库存。
- **接口防重提交**：基于 `userId + 购物车项特征` 通过 Redis `SETNX`（3 秒 TTL）拦截短时间连点重复下单（返回 `429`）。

### 4. 超时未支付自动关单（RocketMQ + 定时补偿）
- **延迟消息主链路**：下单事务提交后（`TransactionSynchronization.afterCommit`），向 RocketMQ 发送携带 `orderNo` 的延迟消息。
- **分布式锁 + 状态机幂等关单**：消费者收到消息后，通过 Redis 分布式锁（`tomatomall:lock:order:{orderNo}`，与支付回调 `paySuccess` 共用同一把锁）防并发冲突；执行 `WHERE order_no = ? AND order_status = 0` 幂等更新为超时关闭（`-2`），随后同步回补 MySQL 库存与 Redis 库存并失效详情缓存。
- **定时任务兜底补偿**：`@Scheduled` 每 5 分钟扫描一次超过 15 分钟仍处于待支付状态的订单，复用同一套加锁关单与库存释放逻辑，防止 MQ 丢失消息。

---

## 技术栈

| 分类 | 技术选型 |
| --- | --- |
| 核心框架 | Spring Boot 2.7.5 (JDK 8+), Spring Security, Spring MVC |
| 数据持久 | MySQL 8.0, MyBatis 2.2.2, HikariCP |
| 缓存与锁 | Caffeine (L1), Redis 7 + Lettuce (L2 / Pub/Sub / Lua / 分布式锁) |
| 消息队列 | Apache RocketMQ 4.9.7 (`rocketmq-spring-boot-starter 2.2.3`) |
| 认证与文档 | JJWT 0.11.5, BCrypt, Springfox OpenAPI 3 (Swagger UI), Actuator |

---

## 快速启动

### 1. 一键启动全部中间件（MySQL + Redis + RocketMQ）
根目录已内置 `docker-compose.yml`，首次启动会自动执行 `src/main/resources/sql/tomatomall_schema.sql` 初始化库表及测试图书数据：

```bash
docker compose up -d
docker compose ps
```

### 2. 启动后端服务
```bash
mvn spring-boot:run
```
- 服务地址：`http://localhost:28019`
- Swagger API 文档：`http://localhost:28019/swagger-ui/index.html`
- 缓存命中率监控：`http://localhost:28019/actuator/cacheStats`

---

## 核心功能测试与压测指南

### 1. 认证与双 Token 流程
```bash
# C端用户注册（BCrypt加密入库）
curl -X POST http://localhost:28019/api/v1/user/register \
  -H "Content-Type: application/json" \
  -d '{"loginName":"13800138000","password":"Password123"}'

# C端用户登录（返回 accessToken + refreshToken）
curl -X POST http://localhost:28019/api/v1/user/login \
  -H "Content-Type: application/json" \
  -d '{"loginName":"13800138000","passwordMd5":"Password123"}'

# 使用 RefreshToken 刷新 AccessToken
curl -X POST http://localhost:28019/api/v1/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"<REFRESH_TOKEN>"}'

# 管理员登录（默认账号 admin / 123456）
curl -X POST http://localhost:28019/manage-api/v1/adminUser/login \
  -H "Content-Type: application/json" \
  -d '{"userName":"admin","passwordMd5":"123456"}'
```

### 2. 多级缓存命中率验证
```bash
# 连续请求图书详情（观察日志从 [Cache-MISS] level=DB -> [Cache-HIT] level=L1(Caffeine)）
curl -X GET http://localhost:28019/api/v1/goods/detail/10003

# 查询实时缓存命中率（压测前可用 DELETE 清零计数）
curl -X GET http://localhost:28019/actuator/cacheStats
```

### 3. 高并发防超卖（JMeter 压测）
1. 先调用管理端接口预热图书库存至 Redis：
```bash
curl -X POST http://localhost:28019/manage-api/v1/goods/stock/warmup \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <ADMIN_ACCESS_TOKEN>" \
  -d '{"ids":[10003,10004]}'
```
2. JMeter 配置 `POST http://localhost:28019/api/v1/saveOrder`，Header 携带 `Authorization: Bearer ${accessToken}`，配合 CSV Data Set Config 参数化多用户入参：
```json
{
  "cartItemIds": [${cartItemId}],
  "addressId": ${addressId}
}
```

### 4. 超时未支付自动关单验证（30 秒快速验证）
启动时将 RocketMQ 延迟级别覆盖为 `4`（对应 30 秒）：
```bash
mvn spring-boot:run -Dspring-boot.run.arguments="--tomatomall.order.timeout-delay-level=4"
```
调用 `/api/v1/saveOrder` 下单但不支付，等待 30 秒后观察 `[Order-Timeout-Consumer]` 与 `[Order-Timeout-Close]` 日志，订单状态自动变更为 `-2`（超时关闭），MySQL 与 Redis 库存同步回补。
