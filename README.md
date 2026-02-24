# 即时消息通信系统 (DYIM)

## 基础设施（Docker Compose）

第一步已搭建的中间件：

| 服务 | 镜像 | 默认端口 | 说明 |
|------|------|----------|------|
| RocketMQ NameServer | apache/rocketmq:5.3.2 | 9876 | 命名服务 |
| RocketMQ Broker | apache/rocketmq:5.3.2 | 10909, 10911, 10912 | 消息存储与投递 |
| RocketMQ Proxy | apache/rocketmq:5.3.2 | 8080 (gRPC), 8081 (HTTP) | 客户端接入 |
| Redis | redis:7-alpine | 6379 | 缓存 / 会话 |
| MongoDB | mongo:7 | 27017 | 消息/文档存储 |
| PostgreSQL | postgres:16-alpine | 5432 | 关系型数据 |

### 启动

```bash
# 使用默认配置
docker compose up -d

# 使用自定义环境变量（先复制并编辑 .env）
cp .env.example .env
docker compose up -d
```

### 停止

```bash
docker compose down
```

### 连接信息（默认）

- **RocketMQ**  
  - 应用连接 Proxy：`localhost:8081`（或 `localhost:8080` gRPC）  
  - NameServer：`localhost:9876`（仅集群内部使用）

- **Redis**  
  - `localhost:6379`，无密码

- **MongoDB**  
  - URI：`mongodb://root:mongopass@localhost:27017/dyim?authSource=admin`

- **PostgreSQL**  
  - Host: `localhost:5432`  
  - User: `dyim`  
  - Password: `dyimpass`  
  - Database: `dyim`

### RocketMQ 创建 Topic（应用使用 dyim_chat）

```bash
cd docker
docker compose exec rocketmq-broker sh
# 容器内若为 5.x：
sh mqadmin updatetopic -t dyim_chat -c DefaultCluster
exit
```

（若 Broker 容器名不同，可用 `docker ps` 查看 RocketMQ broker 容器名后替换。）

### 数据持久化

以下卷在 `docker compose down` 后仍会保留数据，需清空时再执行对应命令：

- `redis-data` — Redis 持久化
- `mongodb-data` — MongoDB 数据
- `postgres-data` — PostgreSQL 数据

删除卷（会丢失数据）：

```bash
docker compose down -v
```

---

## 应用模块（Maven 多模块）

| 模块 | 说明 | 端口/入口 |
|------|------|-----------|
| **dyim-shared** | 公共库：Packet 协议（Protobuf）、错误码、帧常量 | - |
| **im-auth** | 登录服务：`POST /login` → `{token, uid}` | 8082 |
| **im-dispatcher** | 调度：`GET /gateways` → 从 Redis 返回可用 Gateway 列表 | 8083 |
| **im-netty-gateway** | TCP 网关：注册 Redis、LengthField 解帧、Login 鉴权、Chat 投递 MQ | TCP 9090 |
| **im-mq-consumer** | 调试消费者：订阅 dyim_chat，打印 msgId 与 body | - |
| **im-client** | 测试客户端：Auth 登录 → 获取 Gateway → TCP 发 Login/Chat/定时 Heartbeat | - |

### 编译

```bash
mvn compile
```

### 运行顺序（本地）

1. **基础设施**：在 `docker/` 下执行 `docker compose up -d`，并创建 Topic `dyim_chat`（见上）。
2. **Auth**：`mvn -pl im-auth spring-boot:run`
3. **Dispatcher**：`mvn -pl im-dispatcher spring-boot:run`
4. **Gateway**：`mvn -pl im-netty-gateway spring-boot:run`
5. **MQ Consumer（可选）**：`mvn -pl im-mq-consumer spring-boot:run`
6. **测试客户端**：`mvn -pl im-client exec:java`

客户端默认连 `localhost:8082`（Auth）、`localhost:8083`（Dispatcher）、Gateway 由 Dispatcher 返回（默认 `localhost:9090`）。可通过 `-Dauth.base=...`、`-Ddispatch.base=...` 覆盖。
