# RSS 资讯聚合平台

基于 Spring Boot 多模块架构的 RSS 新闻聚合系统。定时抓取多个 RSS 源，布隆过滤器毫秒级去重，Jsoup 正文抽取结构化存储，Redis 缓存高频接口，Vue 3 前端时间线信息流展示。

## 架构

```
                  ┌─────────────────┐
   RSS 源 ──────▶ │    crawler      │
 (ROME 解析)      │ 布隆过滤器去重    │
                  │ Jsoup 正文抽取   │
                  │ 入库 MySQL       │
                  └────────┬────────┘
                           │
                           ▼
                      ┌─────────┐
                      │  MySQL  │
                      └────┬────┘
                           │
                  ┌────────▼────────┐   Redis 缓存(首页5min)   ┌──────────┐
                  │   api-server    │ ◀──────────────────────│ frontend │
                  │ 资讯流 REST API  │       /api/v1/articles  │ Vue3+TW  │
                  └─────────────────┘                         └──────────┘
```

## 模块

| 模块 | 端口 | 职责 |
|------|------|------|
| `common` | - | 实体 / Mapper / DTO(被各模块依赖) |
| `crawler` | 8081 | ROME 解析 RSS、Redisson 布隆过滤器去重、Jsoup 正文抽取、入库；`@Scheduled` 定时抓取 |
| `api-server` | 8083 | 资讯流 REST API，首页 Redis 缓存 5 分钟 |
| `frontend` | 5173 | Vue 3 + Tailwind 单列时间线信息流 |

## 技术栈

Spring Boot 3.4.5 / JDK 17 / MyBatis-Plus 3.5.7 / ROME 2.1 / Jsoup 1.18 / Redisson 3.27 / Redis / MySQL 8

## 技术亮点

- **毫秒级去重**：Redisson 布隆过滤器(100万容量, 0.1%误判率)先判 `original_url`，DB 唯一索引做并发/误判兜底
- **正文抽取引擎**：启发式 CSS 选择器定位正文容器 → 噪声节点清理 → DOM 遍历转结构化块(段落/标题/图片/引用/代码)
- **双模式内容处理**：全文型 RSS 直接结构化(零网络请求) / 摘要型 RSS 抓原文网页 + 失败回退
- **选择性缓存**：首页(page=1)高频访问走 Redis 缓存(5分钟 TTL)，后续页直接查 DB
- **异常隔离**：单源失败不影响整体抓取，定时任务使用 fixedDelay 防堆积

## 启动步骤

### 1. 中间件

```bash
cd ai-news-platform
docker compose up -d          # 启动 MySQL / Redis
docker compose ps             # 等待 healthy
```

首次启动 MySQL 会自动执行 `sql/init.sql` 建表并写入示例订阅源。

### 2. 编译后端

```bash
mvn clean install -DskipTests
```

### 3. 启动应用

```bash
java -jar crawler/target/crawler-1.0.0.jar       # 开始定时抓取
java -jar api-server/target/api-server-1.0.0.jar # 对外 API
```

### 4. 前端

```bash
cd frontend
npm install
npm run dev        # http://localhost:5173 (已代理 /api 到 8083)
```

## 接口

```
GET /api/v1/articles?page=1&size=10
```

返回按 `publish_time` 倒序的文章列表，每条含正文摘要。`page=1` 命中 5 分钟 Redis 缓存。

```
GET /api/v1/articles/{id}
```

返回文章详情，含结构化正文块(前端按块自行排版，不依赖原站CSS)。
