# 测试说明

本文件列出仓库中的自动化测试及其覆盖的场景，可作为报告中“功能测试”一节的素材。测试全部使用虚构账号与虚构收件资料，不向外部邮箱发信。

## 如何运行

| 命令                                    | 内容                                                                                          |
| --------------------------------------- | --------------------------------------------------------------------------------------------- |
| `python scripts/local.py build`         | 前端代码检查、格式检查、前端测试与构建，然后运行后端全部测试、格式检查并生成覆盖率报告        |
| `cd backend && mvn verify`              | 仅后端：测试、Spotless 格式检查、JaCoCo 覆盖率报告（`backend/target/site/jacoco/index.html`） |
| `cd frontend && pnpm lint && pnpm test` | 仅前端：ESLint 与单元测试                                                                     |
| `python scripts/smoke_test.py`          | 应用运行时的 19 项购物、权限、MySQL 与 SMTP 流程检查                                          |
| `python scripts/admin_smoke_test.py`    | 应用运行时的 9 项后台检查（报表、上传、订单检索）                                             |
| `python scripts/test_mail_capture.py`   | 本地测试邮箱工具的 2 项测试                                                                   |

后端测试默认使用 H2（MySQL 兼容模式），每个测试类使用独立的内存库，互不影响。`MySqlIntegrationTest` 需要设置 `MYSQL_TEST_URL`、`MYSQL_TEST_USER`、`MYSQL_TEST_PASSWORD` 才会运行，本机默认跳过，GitHub Actions 中会连接 MySQL 8.4 实际执行。

## 数量

| 范围           | 优化前（2026年11月9日）          | 现在                                |
| -------------- | -------------------------------- | ----------------------------------- |
| 后端测试       | 29 项（28 项 H2 + 1 项 MySQL）   | 69 项（68 项 H2 + 1 项 MySQL）      |
| 前端测试       | 10 项                            | 14 项                               |
| HTTP 冒烟检查  | 19 + 9 项                        | 19 + 9 项（脚本随接口调整同步修正） |
| 后端行覆盖率   | 未统计完整（基线指令覆盖率 70%） | 97.1%（939 / 967 行）               |
| 后端分支覆盖率 | 46%                              | 79.6%（180 / 226）                  |

覆盖率由 JaCoCo 在 H2 测试运行时统计。基线的数字只统计到测试中加载过的类，当时预置演示数据等代码完全没有被执行，因此两组数字不是在同一口径下比较，但方向一致：此前未被测试触达的代码现在大多被覆盖。

## 后端测试用例

“对应需求”一栏使用 `docs/requirements.md` 中的编号。

### 认证与权限

| 测试类              | 用例                                                 | 验证内容                                             | 对应需求 |
| ------------------- | ---------------------------------------------------- | ---------------------------------------------------- | -------- |
| ShoppingFlowTest    | registrationLoginLogoutAndCsrfWork                   | 注册、登录、退出完整流程；写请求缺少 CSRF 令牌被拒绝 | C01      |
| ShoppingFlowTest    | customerCannotReadAnotherCustomersOrderOrAccessAdmin | 顾客读取他人订单得到 404；访问后台接口得到 403       | C01、C06 |
| AuthBoundaryTest    | roleFieldInRegistrationCannotGrantAdminAccess        | 注册时提交 `role: ADMIN` 不会获得管理员权限          | C01      |
| AuthBoundaryTest    | multibytePasswordBeyondBcryptLimitIsRejectedAsInput  | 超过 BCrypt 72 字节上限的多字节密码被拒绝            | C01      |
| AdminOrderApiTest   | onlyAdministratorsCanShip                            | 顾客发货得到 403，未登录得到 401                     | A02      |
| AdminProductApiTest | onlyAdministratorsWithCsrfMayManageProducts          | 未登录 401；顾客 403；缺少 CSRF 令牌 403             | A01      |
| AdminMailApiTest    | mailRecordsAreVisibleToAdministratorsOnly            | 邮件记录只对管理员开放                               | C05      |
| CartApiTest         | anonymousReadsAndUnsignedWritesAreRejected           | 未登录读取购物袋 401；已登录但无 CSRF 令牌的写入 403 | C03      |

### 商品

| 测试类              | 用例                                                        | 验证内容                                                 | 对应需求 |
| ------------------- | ----------------------------------------------------------- | -------------------------------------------------------- | -------- |
| ProductApiTest      | paginationKeepsTotalAndLimitsItems                          | 分页返回正确的总数与条数                                 | C02      |
| ProductApiTest      | combinedSearchAndCategoryReturnMatchingProduct              | 关键字与分类组合筛选                                     | C02      |
| ProductApiTest      | sqlAndWildcardCharactersAreLiteralSearchInput               | SQL 片段和 `%`、`_` 被当作普通字符，不能改变查询结果     | C02      |
| ProductApiTest      | invalidPagingIsRejected                                     | 页码越界返回 400                                         | C02      |
| ProductApiTest      | missingProductReturns404                                    | 不存在的商品返回 404                                     | C02      |
| ProductApiTest      | databaseHealthIsChecked                                     | 健康检查返回 UP                                          | —        |
| ProductSortTest     | pricesAreSortedAcrossPageBoundaries                         | 价格排序在翻页后仍然正确                                 | C02      |
| ProductSortTest     | arbitrarySqlCannotBeUsedAsASortExpression                   | 排序参数只能是白名单中的值                               | C02      |
| CatalogDataTest     | everyActiveProductHasAPriceStockAndALocalImage              | 每件在售商品都有价格、库存和本地图片                     | C02      |
| CatalogDataTest     | bookDescriptionsDescribeTheLocalIllustratedCovers           | 书目描述与“原创示意封面”的说明一致                       | C02      |
| AdminProductApiTest | aProductCanBeCreatedEditedAndFoundBySearch                  | 新增、修改商品后可按名称检索到                           | A01      |
| AdminProductApiTest | takingAProductDownHidesItWithoutErasingItAndItCanBeRestored | 下架后顾客看不到、后台仍可管理，并可重新上架             | A01      |
| AdminProductApiTest | invalidInputIsRejected                                      | 非法价格、库存等输入返回 400                             | A01      |
| AdminToolsTest      | merchantMetadataIsValidJsonAndHasTraceableOriginalPricing   | 多图与规格是合法 JSON，来源价格和链接可追溯              | C02      |
| AdminToolsTest      | safeImageUploadUsesGeneratedFilenameAndIsReadable           | 上传的图片使用服务器生成的文件名，并可通过返回的路径读取 | A01      |
| AdminToolsTest      | executableOrOversizedUploadsAndCustomerUploadsAreRejected   | SVG、超过 4MB 的图片、顾客身份上传都被拒绝               | A01      |

### 购物袋

| 测试类      | 用例                                           | 验证内容                                                    | 对应需求 |
| ----------- | ---------------------------------------------- | ----------------------------------------------------------- | -------- |
| CartApiTest | amountsAndCountsComeFromTheDatabase            | 总金额与件数由服务器按单价计算                              | C03      |
| CartApiTest | quantityCanBeChangedAndItemRemoved             | 修改数量、移除商品                                          | C03      |
| CartApiTest | invalidQuantitiesAndUnknownProductsAreRejected | 数量为 0 或 100、缺少商品编号返回 400；不存在的商品返回 404 | C03      |
| CartApiTest | stockAndShelfStatusLimitWhatCanBeAdded         | 超过库存或已下架的商品不能加入（409）                       | C03      |
| CartApiTest | cartsAreIsolatedPerCustomer                    | 顾客之间购物袋互相隔离                                      | C03      |

### 订单与付款

| 测试类               | 用例                                                            | 验证内容                                                         | 对应需求 |
| -------------------- | --------------------------------------------------------------- | ---------------------------------------------------------------- | -------- |
| OrderApiTest         | theOrderAmountComesFromTheDatabaseNotTheClient                  | 请求体中伪造的金额被忽略；下单扣减库存并清空购物袋               | C04      |
| OrderApiTest         | checkoutNeedsAWellFormedKeyAndAValidAddress                     | 缺少或格式错误的幂等键、非法邮箱都返回 400，且不产生订单         | C04      |
| OrderApiTest         | anEmptyCartCannotBeCheckedOut                                   | 空购物袋不能下单（409）                                          | C04      |
| OrderApiTest         | replayingTheSameKeyReturnsTheSameOrderWithoutChargingStockTwice | 同一个幂等键重试返回同一订单，库存只扣一次                       | C04      |
| OrderApiTest         | paymentIsIdempotentAndPrecedesShipmentAndCompletion             | 重复付款只有一条付款记录；付款后返回付款记录；未发货不能确认收货 | C04、C06 |
| OrderApiTest         | cancellationRestoresStockAndClosesTheOrder                      | 取消后恢复库存；重复取消不会再次恢复                             | C06      |
| OrderApiTest         | ordersCanBeListedByStatusAndPage                                | 按状态筛选与分页                                                 | C06      |
| OrderApiTest         | anotherCustomersOrderIsInvisible                                | 他人订单不可见、不可付款                                         | C06      |
| OrderStatusTest      | onlyTheDocumentedTransitionsAreAllowed                          | 状态机只允许规定的流转                                           | C06      |
| OrderStatusTest      | revenueOnlyCountsPaidShippedAndCompletedOrders                  | 销售额只统计已付款、已发货、已完成的订单                         | A03      |
| OrderStatusTest      | statusNamesRoundTripAndUnknownNamesAreRejected                  | 状态名与枚举互相转换；未知状态名报错                             | C06      |
| OrderExpirationTest  | expiredUnpaidOrderReleasesItsReservationExactlyOnce             | 超时未付款的订单被取消并恢复库存，只恢复一次                     | C06      |
| OrderExpirationTest  | paidOrderKeepsItsStockReservationAfterTheTimeout                | 已付款的订单不会因超时被取消                                     | C06      |
| OrderMaintenanceTest | oneRunCancelsEveryExpiredOrderAndLeavesTheOthersAlone           | 定时任务一轮处理全部超时订单，未超时的保持不变                   | C06      |
| OrderMaintenanceTest | aFailingOrderDoesNotStopTheOthers                               | 单个订单处理失败不影响同一轮的其他订单                           | C06      |
| ShoppingFlowTest     | onlyOneBuyerCanReserveTheLastItem                               | 两个并发事务抢购最后一件，只有一人成功，库存不为负               | C04      |
| ShoppingFlowTest     | failedCheckoutRollsBackPreviouslyReservedStock                  | 多商品订单中一件库存不足，前面扣掉的库存全部回滚                 | C04      |
| ShoppingFlowTest     | checkoutIsIdempotentAndPaymentCannotBeDuplicated                | 下单幂等、付款不重复记账                                         | C04      |
| ShoppingFlowTest     | cancellationRestoresStockExactlyOnce                            | 取消恰好恢复一次库存                                             | C06      |

### 发货与邮件

| 测试类              | 用例                                              | 验证内容                                             | 对应需求 |
| ------------------- | ------------------------------------------------- | ---------------------------------------------------- | -------- |
| ShoppingFlowTest    | shippingRequiresPaymentAndQueuesMailAtomically    | 未付款不能发货；发货后生成一封邮件；不能重复发货     | C05、A02 |
| AdminOrderApiTest   | onlyAPaidOrderCanBeShippedAndOnlyOnce             | 通过接口发货：记录物流单号、发件箱正好一条任务       | C05、A02 |
| AdminOrderApiTest   | aTrackingNumberIsRequired                         | 物流单号为空白时返回 400 与中文说明                  | A02      |
| MailReliabilityTest | successfulLocalSmtpIsMarkedCaptured               | 本地测试邮箱发送成功后状态为 CAPTURED                | C05      |
| MailReliabilityTest | failuresAreRetriedWithDelayRatherThanImmediately  | 发送失败后状态为 FAILED，并按延后时间重试            | C05      |
| MailReliabilityTest | staleClaimCanBeRecoveredAfterAWorkerCrash         | 处理进程崩溃后，长时间停留在“发送中”的任务被放回队列 | C05      |
| AdminMailApiTest    | shipmentMailIsListedAndOnlyFailedMailCanBeRetried | 后台能列出邮件及订单号；只有失败的邮件可以重试       | C05      |

### 统计、预置数据与错误说明

| 测试类                    | 用例                                                           | 验证内容                                                               | 对应需求 |
| ------------------------- | -------------------------------------------------------------- | ---------------------------------------------------------------------- | -------- |
| AdminStatsConsistencyTest | summaryMatchesTheOrdersItIsComputedFrom                        | 销售额、订单数、趋势合计、畅销榜合计与写入的订单逐项一致               | A03      |
| AdminStatsConsistencyTest | sampleOrdersCanBeExcludedFromTheReport                         | 可以排除预置演示订单                                                   | A03      |
| AdminToolsTest            | reportsSeparatePaymentDateFromCreationDateAndCanExcludeSamples | 订单数按创建日期、销售额按付款日期统计；CSV 可导出                     | A03      |
| AdminToolsTest            | invalidReportRangeAndUnauthorizedExportAreRejected             | 非法日期范围 400；未登录 401；顾客 403                                 | A03      |
| AdminToolsTest            | adminOrderSearchEscapesWildcardsAndProductCanBeRestored        | 订单号检索把 `%` 当作普通字符                                          | A02      |
| DemoDataSeederTest        | sampleOrdersAreMarkedAndMatchTheirPayments                     | 预置订单数量固定、全部带标记，付款记录与订单状态一致                   | —        |
| DemoDataSeederTest        | samplePaymentsShowUpInTheAdminOrderList                        | 后台订单列表能看到预置订单的付款记录                                   | —        |
| DemoDataSeederTest        | runningTheSeederAgainAddsNothing                               | 重复启动不会重复生成预置订单                                           | —        |
| ApiErrorsTest             | anInvalidFieldIsNamedWithAChineseExplanation                   | 收件邮箱格式错误时返回“收件邮箱格式不正确”与出错字段                   | —        |
| ApiErrorsTest             | everyInvalidFieldIsListedAtOnce                                | 多个字段同时出错时一次全部指出                                         | —        |
| ApiErrorsTest             | queryParametersOutsideTheirRangeAreNamed                       | `page=0`、`sort=bad`、`page=abc` 返回 400 并指出参数名                 | —        |
| ApiErrorsTest             | aMissingOrMalformedIdempotencyKeyIsReported                    | 缺少或格式错误的幂等键返回 400 与说明                                  | —        |
| ApiErrorsTest             | aBodyThatCannotBeParsedIsRejected                              | JSON 不完整或字段类型错误时返回 400                                    | —        |
| MySqlIntegrationTest      | mysqlTransactionRollsBackOrderPaymentAndStock                  | 真实 MySQL 上付款事务回滚后库存与订单状态不变（仅在配置 MySQL 时运行） | C04      |

## 前端测试用例

前端单元测试运行在 Node 上，只覆盖不依赖页面渲染的纯函数。组件没有自动化测试，改动后用浏览器逐页核对（见 `docs/verification.md`）。

| 文件                    | 用例                                                                              | 验证内容                                         |
| ----------------------- | --------------------------------------------------------------------------------- | ------------------------------------------------ |
| `api.test.js`           | expired authentication prompts recovery once and does not replay checkout         | 登录失效时只提示一次重新登录，不自动重放下单请求 |
| `api.test.js`           | incorrect login and forbidden admin access do not trigger a login loop            | 密码错误、权限不足不会触发登录循环               |
| `api.test.js`           | file upload preserves FormData and lets the browser choose its multipart boundary | 上传图片时保留 FormData                          |
| `catalog-state.test.js` | category, keywords, sorting and page survive a URL round trip                     | 搜索、分类、排序、页码写入地址栏后能原样恢复     |
| `catalog-state.test.js` | untrusted URL fields cannot restore unknown sorting or invalid pagination         | 地址栏中不可信的参数被拒绝                       |
| `route.test.js`         | direct cart, order and admin routes survive initialization                        | 直接打开或刷新购物袋、订单、管理页不会被首页覆盖 |
| `format.test.js`        | timestamps are shown as server wall-clock time down to the minute                 | 时间显示到分钟，不带时区换算                     |
| `format.test.js`        | a missing timestamp shows a dash                                                  | 缺少时间时显示“—”                                |
| `report-range.test.js`  | valid report ranges include the same date and up to 366 calendar dates            | 合法的日期范围被接受                             |
| `report-range.test.js`  | invalid calendar dates, reversed and excessive ranges cannot hide report controls | 非法日期、颠倒或超过一年的范围被拒绝             |
| `trend.test.js`         | missing days are filled with zero and the busiest day becomes the tallest bar     | 趋势图补齐没有销售额的日期并换算柱高             |
| `trend.test.js`         | small sales still get a visible bar and an empty range does not break the chart   | 小额销售保留最小柱高；空范围不报错               |
| `trend.test.js`         | page count is at least one and rounds up to whole pages                           | 分页页数至少为 1，并向上取整                     |
| `trend.test.js`         | dates are formatted for date inputs using local time                              | 日期按本地时间格式化为 `yyyy-MM-dd`              |

## 运行时冒烟检查

`smoke_test.py` 的 19 项：匿名读取购物袋被拒绝、CSRF 必需、注册与会话、管理员角色限制、商品目录与分页、搜索通配符转义、购物袋金额来自数据库、客户端不能修改金额、下单幂等、库存只占用一次、跨用户访问被拒绝、重复演示付款安全、销售统计包含已付款订单、管理员发货、本地邮箱收到邮件、存在真实 `.eml` 文件、订单历史与确认收货、取消只恢复一次库存、退出后会话失效。

`admin_smoke_test.py` 的 9 项：商家元数据与来源价格、可排除预置订单的统计、非法日期范围被拒绝、CSV 以 UTF-8 导出、订单号检索、图片上传使用安全文件名、上传的图片可读取、SVG 上传被拒绝、顾客不能上传图片。

## 已知不足

- 页面组件没有自动化测试。组件拆分后依靠浏览器逐页操作核对，覆盖的是当时走到的页面和状态。
- `MySqlIntegrationTest` 只有一项事务回滚检查；其余测试运行在 H2 的 MySQL 兼容模式上，与真实 MySQL 的行为差异主要靠冒烟检查发现。
- 分支覆盖率约 80%，未覆盖的主要是图片内容损坏、尺寸超限等少数异常分支，以及个别控制器入口。
