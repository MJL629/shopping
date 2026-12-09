# 拾光小铺

Spring Boot + Vue + MySQL 的校园生活选物商城：商品浏览、账号、购物袋、订单交易、发货通知与销售管理。付款与物流均为课程演示，不产生真实扣款。

## 作者与地址

- 姓名：马嘉玲
- 学号：202430451254
- GitHub：https://github.com/MJL629/shopping
- 本机运行地址：http://127.0.0.1:18080
- 正式线上地址：待完成云端部署和校园网验收。

## 功能

| 编号 | 功能             | 说明                                                                                                                        |
| ---- | ---------------- | --------------------------------------------------------------------------------------------------------------------------- |
| C01  | 注册、登录、注销 | BCrypt 密码哈希、服务端 Session、CSRF 令牌                                                                                  |
| C02  | 商品浏览与查询   | 132 件精选商品（100 条 MUJI 官方文具资料、29 条真实书目、3 件原创样例），关键字、分类、分页与价格排序；多图、规格与来源信息 |
| C03  | 购物袋           | 增删改查、库存校验，金额与件数由服务器计算                                                                                  |
| C04  | 付款             | 演示付款：每个订单只有一条付款记录，重复请求不会重复记账；订单中可查看付款流水号                                            |
| C05  | 发货确认邮件     | 发货与邮件任务在同一事务中写入，失败自动延迟重试，后台可查看记录并手动重试                                                  |
| C06  | 订单状态与历史   | 待付款、待发货、已发货、已完成、已取消；超时 30 分钟自动取消；只能查看自己的订单                                            |
| A01  | 商品目录管理     | 添加、修改、下架与重新上架；JPEG/PNG 图片上传；历史订单保留商品快照                                                         |
| A02  | 订单管理         | 按订单号与状态检索、发货                                                                                                    |
| A03  | 销售统计报表     | 已付款销售额、每日趋势、畅销榜、状态分布，可按日期范围筛选并导出 CSV                                                        |

可选写入 32 笔预置演示订单，在数据库和页面上都明确标记，统计时可排除。邮件状态 `CAPTURED` 表示到达本机测试邮箱，不代表外部邮箱已送达。

## 技术栈

| 部分       | 技术                                                                                                   |
| ---------- | ------------------------------------------------------------------------------------------------------ |
| 后端       | Spring Boot 3.5、Spring Security、Spring JDBC（`JdbcClient`）、Flyway；Java 17 编译基线，运行于 JDK 21 |
| 前端       | Vue 3.5、Vite 7，原生 JavaScript；构建产物打包进后端，同源访问                                         |
| 数据库     | MySQL 8.4（自动测试使用 H2 的 MySQL 兼容模式）                                                         |
| 检查与测试 | JUnit 5、Mockito、JaCoCo；ESLint、Prettier、`node --test`；Spotless、Black                             |
| 部署       | Docker 多阶段构建、Compose、Caddy（HTTPS）                                                             |

## 运行

### 方式一：本机（Windows，使用项目自带脚本）

需要 Python 3.9+ 和 Node.js 24。首次使用依次运行：

```bash
python scripts/setup-local.py   # 把便携 JDK、Maven、MySQL 下载到 .local/
python scripts/local.py build   # 前端检查、测试与构建；后端测试并打包
python scripts/local.py start   # 启动 MySQL、本机测试邮箱和应用
```

之后可以双击项目根目录的 `打开商城.cmd`，或运行 `python scripts/local.py start`，再打开 http://127.0.0.1:18080 。修改代码后运行 `python scripts/local.py build`，再运行 `python scripts/local.py restart`。`停止商城.cmd` 只停止本项目的网页服务，保留数据库数据。

管理员用户名为 `admin`，体验顾客为 `demo`，随机密码保存在本机的 `.local/runtime.json`（不进入仓库）；也可以用虚构资料注册新顾客。

### 方式二：使用标准工具链

已安装 JDK 21、Maven、Node.js 24（含 pnpm）和 MySQL 8.4 时，可以不依赖上述脚本：

```bash
# 1) 前端：安装依赖、检查、测试、构建
cd frontend
pnpm install --frozen-lockfile
pnpm lint && pnpm format:check && pnpm test && pnpm build
cd ..

# 2) 后端：测试并打包（前端构建产物会一并打进 jar）
cd backend && mvn verify && cd ..
```

在 MySQL 中准备一个空数据库和一个只对它有权限的账号（密码请自行替换）：

```sql
CREATE DATABASE shiguang_shop CHARACTER SET utf8mb4;
CREATE USER 'shiguang_app'@'%' IDENTIFIED BY '数据库密码';
GRANT ALL PRIVILEGES ON shiguang_shop.* TO 'shiguang_app'@'%';
```

然后启动应用。表结构和商品数据由 Flyway 在首次启动时自动创建，不需要手工导入（下面是 PowerShell 写法，CMD 请改用 `set 变量=值`）：

```powershell
$env:DB_URL="jdbc:mysql://127.0.0.1:3306/shiguang_shop?useUnicode=true&characterEncoding=UTF-8&connectionTimeZone=Asia/Shanghai"
$env:DB_USERNAME="shiguang_app"; $env:DB_PASSWORD="数据库密码"
$env:DEMO_ADMIN_PASSWORD="至少12位的管理员密码"
$env:DEMO_CUSTOMER_PASSWORD="至少12位的顾客密码"
java -jar backend/target/shop-0.1.0.jar
```

邮件默认发往本机的测试邮箱（`MAIL_MODE=LOCAL_CAPTURE`，端口 11025）。需要本机收件时另开一个窗口运行 `python scripts/mail_capture.py`，否则邮件在后台显示为“发送失败”并自动重试；使用真实 SMTP 时填写 `MAIL_HOST`、`MAIL_PORT`、`MAIL_USERNAME`、`MAIL_PASSWORD`、`MAIL_FROM` 并设置 `MAIL_MODE=SMTP`。

全部配置项及其默认值见 `backend/src/main/resources/application.yml`，每项都可以用同名环境变量覆盖。以上做法已在一个全新的空数据库上实际验证（验证时使用项目脚本启动的本机 MySQL 实例和另一个数据库名）：Flyway 自动执行 14 个迁移，132 件在售商品，可用演示账号登录。

### 部署

`Dockerfile`、`compose.yaml` 和 `deploy/Caddyfile` 提供应用、持久化 MySQL 与 HTTPS 入口；只有公网 IP、暂时没有域名时可以使用 `deploy/compose.http.yaml`。两种方式都先复制 `.env.example` 为 `.env` 并填写密码与 SMTP 信息，步骤见 `docs/deployment.md`。正式云端与校园网访问仍待验收，本机地址不能代替线上地址。

## 验证

| 检查           | 结果（2026年12月9日）                                                                      |
| -------------- | ------------------------------------------------------------------------------------------ |
| 后端测试       | 69 项（68 项在 H2 上通过，1 项 MySQL 专项在 CI 中运行）                                    |
| 后端覆盖率     | 行 97.1%，分支 79.6%                                                                       |
| 前端测试       | 14 项                                                                                      |
| 运行时冒烟检查 | `smoke_test.py` 19 项、`admin_smoke_test.py` 9 项，在本机真实 MySQL 上通过                 |
| 持续集成       | GitHub Actions 在每次推送时执行以上检查，并构建镜像、连接 MySQL 与 SMTP 跑完 19 + 9 项流程 |

用例清单见 `docs/testing.md`，实际验证过程见 `docs/verification.md`。覆盖率报告在运行 `mvn verify` 后生成于 `backend/target/site/jacoco/index.html`。

## 目录说明

| 路径                                      | 用途                                                            |
| ----------------------------------------- | --------------------------------------------------------------- |
| `frontend/src/views`                      | 四个页面：首页、购物袋、我的订单、店铺管理                      |
| `frontend/src/components`                 | 通用组件，以及后台的面板与对话框                                |
| `frontend/src/lib`                        | 接口调用、全局状态、日期与趋势等纯函数                          |
| `frontend/src/styles`                     | 三层样式，加载顺序即层叠顺序                                    |
| `frontend/public/images`                  | 原创插画及本地商品图片                                          |
| `backend/src/main/java/cn/shiguang/shop`  | 按业务分包：`auth`、`product`、`cart`、`order`、`mail`、`admin` |
| `backend/src/main/resources/db/migration` | Flyway 数据库迁移与商品数据                                     |
| `backend/src/test`                        | 集成测试与 HTTP 层测试                                          |
| `scripts`                                 | 环境配置、构建、启动、数据导入、HTTP 验收                       |
| `data/catalog.json`                       | 商品来源记录                                                    |
| `docs`                                    | 需求、设计（含结构图）、接口、测试、验证、部署与 AI 使用记录    |
| `design`                                  | 最初的风格样稿                                                  |

后端分层、E-R 图、订单状态机与时序图见 `docs/architecture.md`；接口见 `docs/api.md`。

## 数据与 AI 使用

精选资料来自 MUJI 美国官方商店、Open Library 及原创文创，早期 DummyJSON 样例作为历史兼容资料保留。来源美元价格与本站人民币演示价格分别记录，详见 `docs/data-sources.md`。

AI 辅助编写的代码在源文件开头和提交说明中都有标注，使用记录在 `docs/ai-usage.md`；其中“本人审阅与修改”一栏需由本人如实填写。

## 已知不足

- 页面组件没有自动化测试，界面改动依靠浏览器逐页核对。
- 样式第三层（`3-review.css`）仍有一部分同名选择器是对前两层的覆盖，合并它们需要逐条核对层叠关系。
- 自动测试主要运行在 H2 的 MySQL 兼容模式上，真实 MySQL 上只有一项事务测试和冒烟检查。
- 线上部署、域名与 HTTPS、外部邮箱收件尚未完成。
