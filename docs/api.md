# 接口说明

所有接口都以 `/api` 开头，返回 JSON；出错时返回 problem+json（见文末）。写操作（POST、PUT、DELETE）必须携带请求头 `X-XSRF-TOKEN`，值来自 `GET /api/auth/session` 返回的 `csrfToken`。

角色一栏：**公开**表示无需登录；**顾客**表示登录即可；**管理员**表示需要 `ADMIN` 角色，否则返回 403。

## 认证

| 方法 | 路径                 | 角色 | 说明                                                |
| ---- | -------------------- | ---- | --------------------------------------------------- |
| GET  | `/api/auth/session`  | 公开 | 当前登录用户（未登录时 `user` 为 null）与 CSRF 令牌 |
| POST | `/api/auth/register` | 公开 | 注册并自动登录，成功返回 201 与用户公开信息         |
| POST | `/api/auth/login`    | 公开 | 登录；用户名或密码错误统一返回 401                  |
| POST | `/api/auth/logout`   | 顾客 | 退出登录，返回 204                                  |

密码只以 BCrypt 哈希保存，接口不返回密码哈希。注册时请求体中的 `role` 字段会被忽略，新用户固定为顾客。

## 商品

| 方法 | 路径                 | 角色 | 说明                                                                                                             |
| ---- | -------------------- | ---- | ---------------------------------------------------------------------------------------------------------------- |
| GET  | `/api/products`      | 公开 | 商品列表。参数：`keyword`、`category`、`page`、`size`、`sort`（`featured`、`price_asc`、`price_desc`、`newest`） |
| GET  | `/api/products/{id}` | 公开 | 商品详情；已下架返回 404                                                                                         |
| GET  | `/api/categories`    | 公开 | 分类列表                                                                                                         |

## 购物袋

| 方法   | 路径                    | 角色 | 说明                                                       |
| ------ | ----------------------- | ---- | ---------------------------------------------------------- |
| GET    | `/api/cart`             | 顾客 | 购物袋：`items`、`totalAmount`、`quantity`                 |
| POST   | `/api/cart`             | 顾客 | 加入商品，请求体 `{ productId, quantity }`；已在袋中则累加 |
| PUT    | `/api/cart/{productId}` | 顾客 | 修改数量，请求体 `{ quantity }`（1 到 99）                 |
| DELETE | `/api/cart/{productId}` | 顾客 | 移除商品                                                   |

金额和件数由服务器按数据库中的单价计算。商品已下架或库存不足返回 409。

## 订单

| 方法 | 路径                        | 角色 | 说明                                                                                                |
| ---- | --------------------------- | ---- | --------------------------------------------------------------------------------------------------- |
| GET  | `/api/orders`               | 顾客 | 自己的订单。参数：`status`、`page`、`size`                                                          |
| POST | `/api/orders`               | 顾客 | 下单。必须带请求头 `Idempotency-Key`（16 到 64 位字母、数字或连字符）；请求体为收件资料，不包含金额 |
| GET  | `/api/orders/{id}`          | 顾客 | 订单详情；不是自己的订单按不存在处理，返回 404                                                      |
| POST | `/api/orders/{id}/pay`      | 顾客 | 演示付款，写入一条付款记录                                                                          |
| POST | `/api/orders/{id}/cancel`   | 顾客 | 取消待付款订单并恢复库存                                                                            |
| POST | `/api/orders/{id}/complete` | 顾客 | 确认收货                                                                                            |

订单返回的主要字段：`id`、`orderNumber`、`status`、`totalAmount`、收件资料、`trackingNumber`、`createdAt`、`paidAt`、`shippedAt`、`sample`、`payment`、`items`。`payment` 在付款后才有，包含 `referenceNumber`（流水号）、`amount`、`method`（`DEMO` 为本店演示付款，`FIXTURE` 为预置演示订单）。

同一个 `Idempotency-Key` 重复提交会返回原来的订单，不会再次扣减库存。当前状态不允许的操作返回 409；重复付款、重复取消、重复确认收货返回订单当前状态。

## 后台（管理员）

| 方法   | 路径                               | 说明                                                                          |
| ------ | ---------------------------------- | ----------------------------------------------------------------------------- |
| GET    | `/api/admin/products`              | 商品列表（含已下架）。参数：`keyword`、`page`、`size`                         |
| POST   | `/api/admin/products`              | 新增商品，返回 201 与 `{ id }`                                                |
| PUT    | `/api/admin/products/{id}`         | 修改商品                                                                      |
| DELETE | `/api/admin/products/{id}`         | 下架商品（保留记录和历史订单快照）                                            |
| POST   | `/api/admin/products/{id}/restore` | 重新上架                                                                      |
| POST   | `/api/admin/images`                | 上传图片，multipart 字段 `file`，仅 JPEG/PNG、不超过 4MB；返回 `{ imageUrl }` |
| GET    | `/api/admin/orders`                | 全部订单。参数：`status`、`keyword`（订单号）、`page`、`size`                 |
| POST   | `/api/admin/orders/{id}/ship`      | 发货，请求体 `{ trackingNumber }`；同时写入一封发货确认邮件任务               |
| GET    | `/api/admin/stats`                 | 经营统计。参数：`from`、`to`（yyyy-MM-dd）、`includeSamples`                  |
| GET    | `/api/admin/reports/sales.csv`     | 销售趋势 CSV（带 UTF-8 BOM，Excel 可直接打开）                                |
| GET    | `/api/admin/mail`                  | 最近的发货邮件及发送状态                                                      |
| POST   | `/api/admin/mail/{id}/retry`       | 把发送失败的邮件重新放入队列                                                  |

商品新增与修改的请求体：`name`、`category`、`price`、`stock`、`imageUrl`、`tagline`、`description`、`active`。`imageUrl` 只能是本站已有图片或上传接口生成的路径。

## 健康检查

| 方法 | 路径          | 角色 | 说明                                                               |
| ---- | ------------- | ---- | ------------------------------------------------------------------ |
| GET  | `/api/health` | 公开 | 实际查询一次数据库；启动完成前 `status` 为 `STARTING`，之后为 `UP` |

## 出错时的返回

状态码：400 参数不合法；401 未登录；403 已登录但权限不足或缺少 CSRF 令牌；404 资源不存在；409 状态冲突或唯一键重复；413 上传的图片过大。

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "收件邮箱格式不正确",
  "instance": "/api/orders",
  "errors": [{ "field": "recipientEmail", "message": "收件邮箱格式不正确" }]
}
```

`detail` 是可以直接展示给用户的中文说明，前端读取的就是这个字段。请求体校验失败时，`errors` 按字段列出全部问题；查询参数不合法时 `detail` 会指出参数名，例如“请求参数不合法：page”。
