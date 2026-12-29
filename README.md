# FitLife Agent - 智能饮食记录与营养管理助手

基于大模型 Agent 的健身饮食管理应用：用户用一句话就能记录饮食、查询当日摄入余额、获取饮食推荐，后端自动完成食物解析、营养计算与数据落库。独立完成后端（Spring Boot + AI Agent）、微信小程序与网页版（Vue 3）双端前端及 Docker 部署，已上线公网可真机使用。网页版可直接在手机浏览器打开并添加到主屏幕，无需微信环境。

## 📱 截图预览

| 今日看板 | AI 助手对话 | 体重趋势 |
| --- | --- | --- |
| ![今日看板](docs/screenshots/dashboard.svg) | ![AI 助手对话](docs/screenshots/chat.svg) | ![体重趋势](docs/screenshots/trend.svg) |

> 以上为占位图，替换真实截图的方法见 [docs/screenshots/README.md](docs/screenshots/README.md)。

## ✨ 功能特性

- **AI 对话助手**：自然语言一句话完成「记录 / 查询 / 推荐 / 看趋势」，意图自动识别分流
  - 记录：「午饭吃了 150 克鸡胸肉和一碗米饭」
  - 查询：「今天还能吃多少」「蛋白质够不够」
  - 推荐：「晚饭吃什么」（按剩余热量和蛋白缺口智能搭配）
  - 趋势：「这周体重怎么样」
- **今日看板**：当日热量摄入 / 目标 / 剩余，三大营养素（蛋白 / 碳水 / 脂肪）实时进度
- **手动记录**：内置 580+ 常见食物库，支持按名称、别名、拼音搜索，按早 / 午 / 晚 / 加餐记录
- **拍照识别**：拍一张食物照片，由阿里云百炼 Qwen-VL 识别食物名称与预估克数，后端匹配自有食物库计算营养，用户在确认弹层中修改克数后计入记录
- **体重趋势**：记录体重并可视化近 30 天变化曲线
- **目标自动测算**：基于 Mifflin-St Jeor 公式计算 BMR / TDEE，按减脂 / 维持 / 增肌自动拆分三大营养素目标

## 🛠 技术栈

| 分类 | 技术 |
| --- | --- |
| 后端框架 | Spring Boot 3.4 / Java 17 |
| ORM | MyBatis-Plus 3.5 |
| 数据库 | MySQL 8.0 |
| 缓存 / 记忆 | Redis（redis-stack） |
| AI | Spring AI 1.0 + DeepSeek（文本 Agent）、阿里云百炼 Qwen-VL（拍照识别） |
| 流式输出 | SSE（Server-Sent Events） |
| 小程序前端 | 微信小程序原生（WXML / WXSS / JS）+ Canvas 2D 自绘图表 |
| 网页前端 | Vue 3 + Vite + Vue Router，原生 Canvas 2D 图表，PWA 可添加到主屏幕 |
| 部署 | Docker Compose + Nginx + 阿里云 Ubuntu（可选 Caddy 自动 HTTPS） |

## 🧠 核心设计亮点

### 1. 规则优先 + 模型降级的意图路由
常见表达（记录 / 查询 / 推荐 / 趋势）走关键词规则命中，实现**零延迟、零调用成本**；仅长尾表达调用大模型分类，模型不可用时降级返回能力清单，保证接口始终可用。

### 2. 双通道食物解析合并
饮食记录采用「规则解析 + 大模型结构化抽取」双通道，按 foodId 去重合并——**规则优先、模型补漏**（例如「烤冷面和一杯奶茶」规则只命中奶茶，模型补上烤冷面），任一链路故障不影响整体记录。

### 3. 防幻觉：foodId 一律后端匹配
大模型只允许输出食物名称，**foodId 由后端模糊匹配真实食物库**；System Prompt 与工具描述双重约束「涉及数字必须先调用工具、禁止编造 foodId」，避免模型胡编营养数据。

### 4. 工具调用显式绑定用户 ID
Spring AI 的工具执行在线程池中，ThreadLocal 登录上下文无法传递，因此工具集通过 `bind(userId)` 生成绑定当前用户的实例，**显式携带用户身份**，杜绝多用户数据错乱。

### 5. Redis 多轮对话记忆
用 Redis List 按用户存储多轮记忆，仅保留最近 12 条（约 6 轮）控制 token 开销，**30 分钟滑动过期**；相比 JVM 内存，重启不丢、多实例可共享。

### 6. SSE 流式输出 + 中断降级
查询 / 推荐类回答走 SSE 流式推送，统一事件协议 `meta → delta* → done`，记录类与查询类前端复用一套渲染逻辑；流式中断时若已推送部分文本则保留（避免前端跳变），未推送则降级为模板回答。

### 7. 数据一致性设计
- **营养值快照存储**：饮食记录写入时将热量 / 蛋白 / 碳水 / 脂肪定格成快照，食物库后续修改不影响历史记录
- **每日汇总物化表**：日志增删时在事务内同步重算当日汇总，看板查询走单表 O(1)，避免每次全量扫描日志表
- **目标版本化**：营养目标表只增不改，按生效日期查询，保证历史统计口径一致
- **时区统一**：所有日期由服务端按 Asia/Shanghai 截取，避免客户端时区导致的日期错乱

### 8. 全链路模型不可用降级
大模型关闭 / 调用失败时，记录走规则解析、查询走模板回答、推荐走纯规则算法，**核心功能始终可用**——推荐算法本身用蛋白质缺口倒推主菜克数、剩余热量倒推主食，不依赖模型。

### 9. 多端复用与手机号验证码登录
同一套后端同时服务小程序与网页版：小程序走 `wx.login` 的 code 换 openid，网页版走「手机号 + 短信验证码」登录（`POST /api/auth/sms/send`、`POST /api/auth/phone-login`），未注册手机号验证后自动建档；openid 前缀隔离（`phone_` / `mock_`）、互不影响。验证码存 Redis 5 分钟有效、60 秒发送限流、一次性使用；默认 mock 模式直接回传验证码方便自用，填好阿里云短信参数后一键切换真实发送。网页端直接用浏览器原生 `fetch` 流式读取 SSE，不需要小程序的 `enableChunked` 分块解码；前后端同源部署，无跨域配置成本。

## 📁 项目结构

```
fitlife/
├── backend/                # Spring Boot 后端
│   └── src/main/java/com/fitlife/
│       ├── ai/             # Agent 编排：意图路由 / 双通道解析 / 工具 / 记忆 / 流式
│       ├── controller/     # REST 接口
│       ├── service/        # 业务逻辑（饮食 / 目标 / 用户）
│       ├── entity/         # 数据实体
│       ├── mapper/         # MyBatis-Plus Mapper
│       ├── dto/            # 请求 / 响应对象
│       └── util/           # 营养测算工具
├── miniapp/                # 微信小程序前端
│   └── pages/              # 今日 / 助手 / 记录 / 体重 / 我的
├── web/                    # 网页版前端（Vue 3 + Vite）
│   └── src/views/          # 今日 / 助手 / 记录 / 体重 / 我的 / 隐私条款
├── deploy/                 # Nginx / Caddy / MySQL 配置
├── sql/                    # 建表脚本 + 食物库种子数据
├── docker-compose.yml      # 本地开发（中间件）
└── docker-compose.prod.yml # 生产部署（app + mysql + redis + nginx）
```

## 🚀 快速开始

### 环境要求
- JDK 17、Maven 3.6+
- Docker（用于启动 MySQL / Redis），或自行准备本地 MySQL 8 + Redis
- 微信开发者工具

### 1. 启动中间件
```bash
docker compose up -d
```
会启动 MySQL（映射宿主机 `3307`）和 Redis（`6379`），并自动执行 `sql/` 下的建表与种子数据脚本。

### 2. 启动后端
```bash
cd backend
# 可选：配置 DeepSeek API Key，不配则 Agent 自动降级为规则链路，功能仍可用
# PowerShell: $env:AI_API_KEY="你的key"
mvn spring-boot:run
```
验证：
```bash
curl http://localhost:8080/api/health
# 返回 {"code":0,"data":"UP"}
```

### 3. 运行小程序
用微信开发者工具导入 `miniapp` 目录，确认 `miniapp/utils/api.js` 中 `ENV` 设为 `local`（本地开发）或 `prod`（已部署后端），编译预览即可。

### 4. 运行网页版
```bash
cd web
npm install
npm run dev
```
打开 `http://localhost:5173`。开发模式下 `/api` 由 Vite 代理到本机 `http://localhost:8080`，无需配置跨域。

## 🌐 生产部署

1. 在服务器创建 `.env`（参考 `.env.example`），填入数据库密码、AI Key、小程序 AppID / Secret：
   ```
   MYSQL_ROOT_PASSWORD=你的密码
   AI_API_KEY=你的key
   WX_APPID=你的appid
   WX_SECRET=你的secret
   WX_MOCK=false
   ```
2. 构建前端并上传静态资源（服务器无需 Node，本地执行）：
   ```bash
   cd web
   npm ci
   npm run build
   ```
   把生成的 `web/dist` 目录上传到服务器的 `/opt/fitlife/web/dist`。
3. 一键启动：
   ```bash
   docker compose -f docker-compose.prod.yml up -d --build
   ```
   同一 `8088` 端口由 nginx 托管 `web/dist` 静态页面并反代 `/api`；手机浏览器访问 `http://服务器IP:8088` 即可使用。
4. 放行云服务器安全组对应端口（默认 `8088`），小程序体验版开启调试模式即可真机访问。
5. 可选 HTTPS（需要已备案域名解析到服务器）：在 `.env` 填入 `SITE_DOMAIN`，执行：
   ```bash
   docker compose -f docker-compose.prod.yml --profile https up -d
   ```
   Caddy 会自动申请并续期证书，将 HTTPS 流量转发给 nginx。同时把 `miniapp/utils/api.js` 的 `prod.baseUrl` 改成 `https://你的域名`。

## 🔑 环境变量

| 变量 | 说明 | 默认值 |
| --- | --- | --- |
| `MYSQL_ROOT_PASSWORD` | 数据库 root 密码（生产必填） | - |
| `AI_API_KEY` | DeepSeek API Key，留空则 Agent 降级规则链路 | 空 |
| `WX_APPID` | 小程序 AppID（正式版必填） | 空 |
| `WX_SECRET` | 小程序 Secret（正式版必填） | 空 |
| `WX_MOCK` | 是否 mock 登录（本地 true / 生产 false） | true |
| `SMS_ENABLED` | 是否启用真实阿里云短信（false 为 mock，验证码回传前端） | false |
| `SMS_ACCESS_KEY_ID` | 阿里云 AccessKey ID（启用短信时必填） | 空 |
| `SMS_ACCESS_KEY_SECRET` | 阿里云 AccessKey Secret（启用短信时必填） | 空 |
| `SMS_SIGN_NAME` | 阿里云短信签名（需审核通过） | 空 |
| `SMS_TEMPLATE_CODE` | 阿里云短信模板 Code（变量名需为 `code`） | 空 |
| `VISION_ENABLED` | 是否启用拍照识别 | true |
| `VISION_API_KEY` | 阿里云百炼 API Key（拍照识别必填，留空则接口提示未配置） | 空 |
| `VISION_MODEL` | 视觉模型名称（默认 `qwen-vl-plus`，可换 `qwen-vl-max`） | qwen-vl-plus |

## 📄 License

MIT
