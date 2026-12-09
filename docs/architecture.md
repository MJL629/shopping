# 拾光小铺系统设计

## 技术与运行方式

后端使用 Spring Boot 3.5.16，Java 编译基线17，本机以 Microsoft OpenJDK 21 运行。前端使用 Vue 3.5 和 Vite 7。数据库为 MySQL 8.4，Flyway 按版本执行建表及样例数据迁移。Vue 构建结果打包进后端，正式运行时通过同一个地址访问页面与接口。

本地服务仅监听回环地址。工具、数据库、随机生成的本地密码及日志保存在被 Git 忽略的 `.local/` 下。

## 数据模型

- `product`：商品、分类、价格、可售库存、上下架状态和资料来源。
- V11增加多图、规格JSON及来源价格、货币、采集时间；来源价格与本站演示价分别展示。
- `app_user`：顾客及管理员；密码保存为 BCrypt 哈希。
- `cart_item`：按顾客与商品保存购物袋数量。
- `shop_order`：订单、收件资料、状态、总金额与请求幂等键。
- `order_item`：商品名称、图片、单价与数量快照，商品后续修改不改变历史订单。
- `payment_record`：演示付款凭证，每个订单只允许一条。
- `mail_outbox`：与发货状态一起提交的邮件任务，记录发送次数与结果。

## 关键业务

下单先锁定当前顾客，读取购物袋，并通过条件更新扣减库存。所有商品扣减、订单建立、订单项写入及清空购物袋放在同一事务中；任一商品库存不足就全部回滚。客户端提交的金额不会作为订单金额使用。

同一顾客的同一个 `Idempotency-Key` 返回已有订单。演示付款、取消订单和确认收货的重复请求不会重复记账或恢复库存。订单状态依次为待付款、待发货、已发货、已完成；待付款订单可取消并恢复库存。

管理员删除商品采用下架方式，保留历史订单关联。销售额仅计算已付款、已发货和已完成订单；销售趋势按付款日期统计。

销售报表支持日期范围及排除预置数据。订单数量按创建日期过滤，收入及畅销榜按付款日期过滤，避免跨日期付款漏算；CSV使用UTF-8。上传图片保存在独立持久化目录，商品记录保存生成的安全路径。

前端保存筛选、排序、页码及返回浏览位置，翻页后滚动到商品区。购物袋有文字导航和常驻结算入口；登录失效统一要求重新认证，未完成的收件资料仅在当前页面内存中暂存，不持久保存，也不自动重放下单请求。

## 登录与权限

Spring Security 通过服务端 Session 保存登录状态，登录时更换 Session ID。接口按登录状态和管理员角色授权；顾客读取订单时额外检查订单归属。写操作必须携带服务端签发的 CSRF 令牌。前端不会在本地存储中保存登录凭证。

## 邮件与付款的边界

付款是明确标识的课程演示，不产生实际扣款。当前邮件通过 SMTP 到达本地测试邮箱，并保存真实 `.eml` 文件，状态显示 `CAPTURED`；这不等于外部邮箱已收件。可通过环境变量接入正式 SMTP，正式提交报告前仍需验证老师要求的真实收件流程及付款验收口径。

## 代码分层

后端按“接口层—业务层—数据层”组织，每个包对应一块业务。接口层只做参数校验和返回，业务规则与事务写在业务层，SQL 集中在数据层。

| 包        | 主要类                                                                                                    | 职责                                                       |
| --------- | --------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------- |
| `auth`    | `AuthController`、`UserRepository`、`SecurityConfiguration`、`DemoAccounts`                               | 注册、登录、退出；访问规则与 CSRF；演示账号                |
| `product` | `ProductController`、`ProductService`、`ProductRepository`、`AdminProductController`（在 `admin` 包）     | 商品检索、详情、分类；后台商品的增改与上下架               |
| `cart`    | `CartController`、`CartService`                                                                           | 购物袋读写，写入前锁定顾客记录                             |
| `order`   | `OrderController`、`OrderService`、`OrderStatus`、`OrderMaintenance`                                      | 下单事务、状态流转、超时取消                               |
| `mail`    | `MailDispatcher`、`MailService`                                                                           | 发件箱轮询与发送、发送记录                                 |
| `admin`   | `AdminOrderController`、`AdminReportController`、`SalesReports`、`UploadStorage`、`ImageUploadController` | 后台订单、统计报表、图片上传                               |
| 根包      | `ApiErrors`、`ShopProperties`、`HealthController`、`DemoDataSeeder`、`LikePattern`                        | 统一错误说明、自有配置、健康检查、预置演示数据、关键字转义 |

几条贯穿各层的约定：

- 订单状态用枚举 `OrderStatus` 表达，`canMoveTo` 写明允许的流转；读取订单时如果状态名无法识别会直接报错，而不是悄悄当成未知状态。
- 接口返回固定的数据结构（如 `OrderView`、`AdminProductView`、`MailView`），不把数据库行直接返回给页面，字段名不随数据库种类变化。
- 项目自有配置集中在 `ShopProperties`，与 `application.yml` 中的 `shop.*` 一一对应，环境变量名和默认值只写在 `application.yml`。
- 接口出错时统一返回 problem+json，`detail` 是可以直接展示的中文说明；`ApiErrors` 的优先级高于 Spring 自带的默认处理器，否则它不会被调用。
- 日志只记录订单号、用户编号等业务标识，不记录收件人邮箱和密码。

前端 `frontend/src` 的结构：

| 目录               | 内容                                                                                                      |
| ------------------ | --------------------------------------------------------------------------------------------------------- |
| `views`            | 四个页面：`HomeView`、`CartView`、`OrdersView`、`AdminView`                                               |
| `components`       | 通用组件（`ProductImage`、`PaginationBar`、`StateBlock`、`PaymentRecord`、`ProductDialog`、`AuthDialog`） |
| `components/admin` | 后台的四个面板与对话框（`OverviewPanel`、`ProductPanel`、`OrderPanel`、`MailPanel` 等）                   |
| `lib`              | 接口调用、全局状态、纯函数工具（日期、趋势、分页、路由）                                                  |
| `styles`           | 三层样式，加载顺序即层叠顺序                                                                              |

## 结构图

### 系统结构

```mermaid
flowchart LR
  subgraph browser["浏览器：Vue 单页应用"]
    views["views 页面"]
    comps["components 组件"]
    lib["lib：接口调用与状态"]
  end
  subgraph server["Spring Boot：页面与接口同一个地址"]
    security["Spring Security<br/>Session、CSRF、角色"]
    controller["Controller<br/>参数校验"]
    service["Service<br/>事务与业务规则"]
    repository["Repository / JdbcClient"]
    errors["ApiErrors<br/>统一中文错误说明"]
    jobs["定时任务<br/>超时取消、邮件发送"]
  end
  db[("MySQL<br/>Flyway 迁移")]
  smtp["SMTP<br/>本地测试邮箱或正式服务"]
  views --> comps
  views --> lib
  lib -- "fetch /api，带 Cookie 与 X-XSRF-TOKEN" --> security
  security --> controller
  controller --> service
  service --> repository
  repository --> db
  controller -. "校验或解析失败" .-> errors
  jobs -- "读发件箱" --> db
  jobs -- "发送邮件" --> smtp
```

### E-R 图

```mermaid
erDiagram
  app_user ||--o{ cart_item : "购物袋"
  app_user ||--o{ shop_order : "下单"
  product ||--o{ cart_item : "加入"
  product ||--o{ order_item : "被快照引用"
  shop_order ||--|{ order_item : "包含"
  shop_order ||--o| payment_record : "付款记录"
  shop_order ||--o{ mail_outbox : "邮件任务"

  app_user {
    bigint id PK
    varchar username UK "不区分大小写"
    varchar email UK
    varchar password_hash "BCrypt"
    varchar role "ADMIN 或 CUSTOMER"
  }
  product {
    bigint id PK
    varchar name
    varchar category
    decimal price
    int stock
    boolean active
    varchar image_url
    varchar source_type
    text gallery_json
    text specifications_json
  }
  cart_item {
    bigint user_id FK
    bigint product_id FK
    int quantity
  }
  shop_order {
    bigint id PK
    varchar order_number UK
    bigint user_id FK
    varchar request_key "与 user_id 联合唯一"
    varchar status
    decimal total_amount
    varchar recipient_name
    varchar recipient_email
    varchar recipient_phone
    varchar shipping_address
    varchar tracking_number
    datetime created_at
    datetime paid_at
    datetime shipped_at
    boolean sample "是否预置演示订单"
  }
  order_item {
    bigint order_id FK
    bigint product_id FK
    varchar product_name "下单时的快照"
    decimal unit_price
    int quantity
  }
  payment_record {
    bigint order_id UK "每个订单最多一条"
    varchar reference_number UK
    decimal amount
    varchar method "DEMO 或 FIXTURE"
  }
  mail_outbox {
    bigint order_id FK
    varchar recipient
    varchar subject
    text body
    varchar status "PENDING、SENDING、SENT、CAPTURED、FAILED"
    int attempts
    datetime next_attempt_at
    datetime locked_at
  }
```

`cart_item` 以（用户、商品）联合确定一行；`shop_order` 上有（`user_id`、`request_key`）的唯一约束，用来实现下单幂等。表中只列出与业务关系相关的字段。

### 订单状态机

```mermaid
stateDiagram-v2
  [*] --> PENDING_PAYMENT: 下单，扣减库存
  PENDING_PAYMENT --> PAID: 演示付款，写入付款记录
  PENDING_PAYMENT --> CANCELLED: 顾客取消，或超时 30 分钟自动取消，恢复库存
  PAID --> SHIPPED: 管理员发货，同时写入邮件任务
  SHIPPED --> COMPLETED: 顾客确认收货
  CANCELLED --> [*]
  COMPLETED --> [*]
```

状态与允许的下一步写在 `OrderStatus.canMoveTo` 中。重复付款、重复取消、重复确认收货都返回订单当前状态，不会重复记账或重复恢复库存；其余不合法的流转返回 409。

### 下单时序

```mermaid
sequenceDiagram
  participant B as 浏览器
  participant O as OrderService
  participant P as product 表
  participant D as shop_order 等表
  B->>O: POST /api/orders，带 Idempotency-Key
  O->>D: 锁定当前顾客的记录 FOR UPDATE
  O->>D: 按（用户，幂等键）查询已有订单
  alt 已有订单
    O-->>B: 200，返回原订单，不再扣库存
  else 新订单
    loop 购物袋中的每件商品
      O->>P: UPDATE ... WHERE stock >= 数量
      Note over P: 条件更新，库存不足时影响行数为 0
    end
    O->>D: 写入订单与商品快照，清空购物袋
    O-->>B: 200，订单为待付款
  end
  Note over O,D: 以上步骤在同一事务中，任一商品库存不足则全部回滚
```

### 发货邮件（发件箱）

```mermaid
sequenceDiagram
  participant A as 管理员
  participant O as OrderService
  participant X as mail_outbox
  participant M as MailDispatcher
  participant S as SMTP
  A->>O: POST /api/admin/orders/{id}/ship
  O->>X: 订单改为已发货，同时写入一条 PENDING 邮件
  Note over O,X: 同一事务提交，应用重启不会丢任务
  loop 每隔若干秒
    M->>X: 认领到期的任务，状态改为 SENDING
    M->>S: 发送邮件
    alt 发送成功
      M->>X: 状态记为 SENT（本地测试邮箱为 CAPTURED）
    else 发送失败
      M->>X: 状态记为 FAILED，按 30 秒、60 秒……延后重试，最多 3 次
    end
  end
```

发送在数据库事务之外进行，SMTP 暂时不可用不会影响已经提交的发货状态。任务被认领后超过 5 分钟仍未结束，视为处理它的进程已经崩溃，下一轮会把它重新放回队列。
