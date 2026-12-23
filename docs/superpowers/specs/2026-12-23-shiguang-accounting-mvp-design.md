# 拾光记账（ChronoNote）MVP 系统设计规格文档

- **文档版本**：V1.0 (MVP)
- **编写日期**：2026-12-23
- **应用名称**：拾光记账（英文标识：`ChronoNote`，Java 包名：`com.chrononote`）
- **上游基准**：《个人记账 APP 系统详细设计方案（V1.0）》（阶段 1：MVP）
- **文档状态**：待用户评审确认

---

## 1. 概述与全局约束

### 1.1 产品目标
建设「拾光记账」阶段 1（MVP）可运行、账务准确、可扩展的个人记账全栈应用，跑通 **认证 → 个人账本 → 账户与只追加流水 → 分类 → 收支/转账记账 → 账单查询/详情/编辑/删除/复制 → 基础统计 → CSV/Excel 导出** 的完整前后端闭环。普通记账力争在 3～5 秒内完成。

### 1.2 MVP 范围
**纳入范围（Stage 1）**：
- 用户认证与账户安全：微信一键登录（生产标准 OAuth2 + 本地/测试 Mock 一键授权）、更多方式（手机号验证码注册、手机号验证码/密码登录、用户名密码登录）、退出、Access Token / Refresh Token 轮换刷新、个人资料查看与密码修改
- 个人多账本 CRUD、默认账本切换（数据库与鉴权层预留 `app_book_member` 支持后续家庭共享）
- 资金账户 CRUD、启停/隐藏、默认账户、初始余额 `OPENING` 流水、只追加账户流水查询、余额手动调整（`ADJUSTMENT`）、余额重算核对
- 一二级收支分类树管理（新增、编辑、排序、停用/启用，历史引用不物理删除）
- 三类核心交易：支出（`EXPENSE`）、收入（`INCOME`）、转账（`TRANSFER`）
- 交易编辑、删除、撤销（统一通过反向 `REVERSAL` 冲正流水 + `app_operation_log` 审计快照实现，禁止物理删除）
- 写接口幂等控制（`Idempotency-Key` 请求头 + 数据库唯一约束）
- 账单管理：按日期分组列表、关键词搜索、组合筛选（类型/分类/账户/时间区间/金额范围）、稳定分页、详情（含关联转账及操作审计记录）、复制记账
- 基础统计：期间总览（总收入、总支出、结余、储蓄率，支持日/月/年/自定义区间）、分类占比与排行、按日/按月收支趋势
- 数据导出：按当前账单筛选条件导出 CSV（UTF-8 BOM）与 Excel（`.xlsx`，EasyExcel）

**明确延期（Stage 2～4，不在本次 MVP 实现）**：
- 预算管理（总预算、分类预算、提醒阈值）
- 消费退款关联（`REFUND`）
- 借贷业务（`BORROW` / `REPAY` / `LEND` / `COLLECT`）与信用卡账单日/还款周期
- 资产与负债手动估值、净资产快照
- 周期记账规则
- 多币种汇率折算（MVP 固定单本位币 `CNY`，表结构预留 `currency_code` / `base_currency` 字段）
- Redis 缓存与 MinIO 对象存储（MVP 的 Refresh Token 与幂等键均落库持久化，预留接口抽象）
- 家庭共享成员邀请与权限配置界面
- OCR 票据识别、语音记账、自动分类、AI 消费分析、银行/微信/支付宝账单导入

### 1.3 全局技术与工程约束
- **架构形态**：Monorepo 模块化单体（`backend/` + `frontend/` + `docs/` + `docker-compose.yml`）
- **后端栈**：Java 17（`<java.version>17</java.version>`）、Maven 3.9+、Spring Boot 3.4.x、MyBatis-Plus 3.5.x（`mybatis-plus-spring-boot3-starter`）、Flyway、Spring Security、JJWT（HS256）、EasyExcel（导出 `.xlsx`）、springdoc-openapi
- **前端栈**：Node 22 / npm 10、Vue 3、TypeScript、Vite、Vant 4、Pinia、Vue Router 4、Axios、ECharts、Vitest
- **数据库 Profile**：
  - `mysql`（生产/容器部署）：MySQL 8.0、`InnoDB`、`utf8mb4`、Flyway 自动迁移
  - `local`（本机免 Docker 开发联调）：H2 文件库（`MODE=MySQL;DATABASE_TO_LOWER=TRUE`），自动运行 Flyway 迁移
  - `test`（自动化测试）：H2 内存库（`MODE=MySQL;DATABASE_TO_LOWER=TRUE`），每次上下文独立初始化
- **金额与数值规则**：
  - SQL 统一使用 `DECIMAL(18,2)`，Java 统一使用 `BigDecimal`（保留 2 位小数，`RoundingMode.HALF_UP`），**禁止使用 `float` / `double`**。
  - JSON 序列化金额字段保留精确 2 位小数字符串（或精确数值格式化展示），前端金额计算与显示统一采用 `tabular-nums` 等宽数字与千位分隔符。
  - 交易录入金额必须严格 `> 0`。
  - **允许账户负余额**：不因账户余额不足而阻断记账或补录，前端在负余额账户上展示柔和警示标识。
- **时区与编码**：服务端统一默认时区 `Asia/Shanghai`，UTF-8 编码。

---

## 2. Monorepo 目录结构

```text
F:\iwipspace\chrononote\
├── .gitignore
├── docker-compose.yml                # MySQL 8.0 + 后端 + 前端 Nginx 容器编排模板
├── backend/
│   ├── pom.xml                       # Java 17 + Spring Boot 3.4 + MyBatis-Plus + Flyway + JJWT + EasyExcel
│   └── src/
│       ├── main/java/com/chrononote/
│       │   ├── ChronoNoteApplication.java
│       │   ├── common/
│       │   │   ├── api/              # ApiResponse<T>, PageResult<T>, ErrorCode
│       │   │   ├── enums/            # TransactionType, TransactionStatus, AccountType, LedgerType, LedgerDirection, BookType, MemberRole
│       │   │   ├── exception/        # BusinessException, GlobalExceptionHandler
│       │   │   └── util/             # MoneyUtils, HashUtils, TransactionNoGenerator
│       │   ├── config/               # SecurityConfig, MyBatisPlusConfig, JacksonConfig, CorsConfig, OpenApiConfig
│       │   ├── security/             # JwtTokenProvider, JwtAuthenticationFilter, CurrentUser, BookAuthorizationService
│       │   └── module/
│       │       ├── auth/             # 微信一键登录(WeChatOAuthClient)、手机短信验证码(SmsSender)、手机/账号注册登录、Token刷新、资料密码 + UserBootstrapService
│       │       ├── book/             # 账本 CRUD、默认账本、成员校验数据访问
│       │       ├── account/          # 账户 CRUD、流水查询、余额调整、余额核对
│       │       ├── category/         # 一二级分类树 CRUD、排序、启停
│       │       ├── transaction/      # 记账/转账/编辑/删除/撤销/账单分页/详情 + LedgerDomainService
│       │       ├── statistics/       # 总览、储蓄率、分类占比排行、趋势统计
│       │       ├── export/           # CSV (UTF-8 BOM) 与 Excel (.xlsx) 导出
│       │       ├── idempotency/      # Idempotency-Key 持久化防重服务
│       │       └── audit/            # app_operation_log 审计记录写入与查询
│       ├── main/resources/
│       │   ├── application.yml
│       │   ├── application-local.yml
│       │   ├── application-mysql.yml
│       │   └── db/migration/
│       │       └── V1__init_mvp_schema.sql
│       └── test/
│           ├── resources/application-test.yml
│           └── java/com/chrononote/  # 账务核心单元测试 + MockMvc 全链路集成测试
├── frontend/
│   ├── package.json
│   ├── tsconfig.json
│   ├── vite.config.ts
│   ├── index.html
│   └── src/
│       ├── api/                      # http.ts (Axios 拦截器/自动刷新/幂等键) + auth/book/account/category/transaction/statistics/export
│       ├── components/               # AmountInput, CategoryPicker, AccountPicker, DatePicker, TransactionItem, PrivacyAmount
│       ├── layouts/                  # MobileLayout (5 Tab 底部导航 + 中央突出记账入口)
│       ├── router/                   # index.ts (路由定义与认证守卫)
│       ├── stores/                   # user.ts, book.ts, account.ts, category.ts
│       ├── styles/                   # tokens.css, global.css
│       ├── types/                    # api.ts, domain.ts
│       ├── utils/                    # money.ts, date.ts, idempotency.ts, storage.ts
│       └── views/
│           ├── auth/                 # LoginView（微信一键登录主入口 + 更多方式：手机登录/账号登录）, RegisterView（手机验证码注册 + 账号注册）
│           ├── home/                 # HomeView
│           ├── bill/                 # BillListView, BillDetailView
│           ├── transaction/          # TransactionFormView (新增/编辑/复制)
│           ├── statistics/           # StatisticsView
│           ├── account/              # AccountListView, AccountDetailView
│           ├── book/                 # BookManageView
│           ├── category/             # CategoryManageView
│           └── user/                 # UserProfileView
└── docs/
    └── superpowers/
        ├── specs/
        │   └── 2026-12-23-shiguang-accounting-mvp-design.md
        └── plans/
```

---

## 3. 数据库详细设计（13 张 MVP 核心表）

所有表采用 `InnoDB`、`utf8mb4`、`BIGINT PRIMARY KEY AUTO_INCREMENT`，Flyway SQL 兼容 MySQL 8.0 与 H2 MySQL 模式（不使用仅限 MySQL 的特殊存储过程/触发器语法）。

### 3.1 统一枚举定义（对齐原设计方案附录 A）

| 枚举类 | 取值 | 说明 |
|---|---|---|
| `TransactionType` | `EXPENSE`, `INCOME`, `TRANSFER` | MVP 三类核心交易 |
| `TransactionStatus` | `ACTIVE`, `REVERSED`, `DELETED` | 交易生命周期状态 |
| `AccountType` | `CASH`, `BANK`, `E_WALLET`, `SAVING`, `INVESTMENT`, `CREDIT_CARD`, `OTHER` | 资金账户类型 |
| `LedgerType` | `OPENING`, `EXPENSE`, `INCOME`, `TRANSFER_OUT`, `TRANSFER_IN`, `REVERSAL`, `ADJUSTMENT` | 账户流水业务类型 |
| `LedgerDirection` | `IN`, `OUT` | 账户资金变动方向 |
| `BookType` | `PERSONAL`, `FAMILY`, `TRAVEL`, `CUSTOM` | 账本类型 |
| `MemberRole` | `OWNER`, `ADMIN`, `MEMBER`, `VIEWER` | 账本成员角色（MVP 写入 `OWNER`） |
| `OAuthProvider` | `WECHAT` | 第三方登录平台（MVP 支持微信，预留扩展） |
| `SmsScene` | `REGISTER`, `LOGIN` | 短信验证码业务场景 |
| `PhoneLoginType` | `SMS_CODE`, `PASSWORD` | 手机号登录方式 |

### 3.2 表结构定义

#### 1. `app_user`（用户表）
```sql
CREATE TABLE app_user (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username      VARCHAR(64)  NOT NULL,
    nickname      VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(255) NULL,
    phone         VARCHAR(32)  NULL,
    email         VARCHAR(128) NULL,
    avatar_url    VARCHAR(500) NULL,
    base_currency VARCHAR(8)   NOT NULL DEFAULT 'CNY',
    timezone      VARCHAR(64)  NOT NULL DEFAULT 'Asia/Shanghai',
    status        TINYINT      NOT NULL DEFAULT 1,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted       TINYINT      NOT NULL DEFAULT 0,
    CONSTRAINT uk_app_user_username UNIQUE (username),
    CONSTRAINT uk_app_user_phone UNIQUE (phone)
);
```
> 说明：微信一键登录首次创建的用户 `password_hash` 初始为 `NULL`，直至用户主动设置密码；`uk_app_user_phone` 在 MySQL 8.0 与 H2 MySQL 模式下均允许多个 `NULL` 值，同时保证非空手机号唯一。

#### 2. `app_refresh_token`（刷新令牌表）
```sql
CREATE TABLE app_refresh_token (
    id         BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT       NOT NULL,
    token_hash VARCHAR(128) NOT NULL,
    expires_at DATETIME     NOT NULL,
    revoked    TINYINT      NOT NULL DEFAULT 0,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_refresh_token_hash UNIQUE (token_hash)
);
CREATE INDEX idx_app_refresh_token_user ON app_refresh_token (user_id, revoked);
```

#### 3. `app_book`（账本表）
```sql
CREATE TABLE app_book (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book_name     VARCHAR(100) NOT NULL,
    book_type     VARCHAR(20)  NOT NULL DEFAULT 'PERSONAL',
    owner_user_id BIGINT       NOT NULL,
    base_currency VARCHAR(8)   NOT NULL DEFAULT 'CNY',
    description   VARCHAR(500) NULL,
    is_default    TINYINT      NOT NULL DEFAULT 0,
    status        TINYINT      NOT NULL DEFAULT 1,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted       TINYINT      NOT NULL DEFAULT 0
);
CREATE INDEX idx_app_book_owner ON app_book (owner_user_id, deleted);
```

#### 4. `app_book_member`（账本成员与权限表）
```sql
CREATE TABLE app_book_member (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book_id    BIGINT      NOT NULL,
    user_id    BIGINT      NOT NULL,
    role       VARCHAR(20) NOT NULL DEFAULT 'OWNER',
    status     TINYINT     NOT NULL DEFAULT 1,
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_book_member UNIQUE (book_id, user_id)
);
CREATE INDEX idx_app_book_member_user ON app_book_member (user_id, status);
```

#### 5. `app_account`（资金账户表）
```sql
CREATE TABLE app_account (
    id              BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book_id         BIGINT        NOT NULL,
    account_name    VARCHAR(100)  NOT NULL,
    account_type    VARCHAR(30)   NOT NULL,
    currency_code   VARCHAR(8)    NOT NULL DEFAULT 'CNY',
    initial_balance DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    current_balance DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    version         INT           NOT NULL DEFAULT 0,
    icon            VARCHAR(100)  NULL,
    color           VARCHAR(20)   NULL,
    is_default      TINYINT       NOT NULL DEFAULT 0,
    is_hidden       TINYINT       NOT NULL DEFAULT 0,
    status          TINYINT       NOT NULL DEFAULT 1,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         TINYINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_app_account_book ON app_account (book_id, deleted, status);
```

#### 6. `app_category`（收支分类表）
```sql
CREATE TABLE app_category (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book_id       BIGINT       NOT NULL,
    parent_id     BIGINT       NOT NULL DEFAULT 0,
    category_name VARCHAR(100) NOT NULL,
    category_type VARCHAR(20)  NOT NULL,
    icon          VARCHAR(100) NULL,
    color         VARCHAR(20)  NULL,
    sort_no       INT          NOT NULL DEFAULT 0,
    is_default    TINYINT      NOT NULL DEFAULT 0,
    status        TINYINT      NOT NULL DEFAULT 1,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted       TINYINT      NOT NULL DEFAULT 0
);
CREATE INDEX idx_app_category_book_type ON app_category (book_id, category_type, deleted);
CREATE INDEX idx_app_category_parent ON app_category (parent_id);
```

#### 7. `app_transaction`（交易主表）
```sql
CREATE TABLE app_transaction (
    id               BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    transaction_no   VARCHAR(64)   NOT NULL,
    book_id          BIGINT        NOT NULL,
    user_id          BIGINT        NOT NULL,
    transaction_type VARCHAR(30)   NOT NULL,
    category_id      BIGINT        NULL,
    account_id       BIGINT        NULL,
    amount           DECIMAL(18,2) NOT NULL,
    currency_code    VARCHAR(8)    NOT NULL DEFAULT 'CNY',
    transaction_date DATETIME      NOT NULL,
    merchant         VARCHAR(200)  NULL,
    remark           VARCHAR(500)  NULL,
    source_type      VARCHAR(30)   NOT NULL DEFAULT 'MANUAL',
    source_id        BIGINT        NULL,
    status           VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE',
    created_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted          TINYINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_app_transaction_no UNIQUE (transaction_no)
);
CREATE INDEX idx_app_tx_book_date ON app_transaction (book_id, transaction_date, id);
CREATE INDEX idx_app_tx_book_type_date ON app_transaction (book_id, transaction_type, transaction_date);
CREATE INDEX idx_app_tx_account_date ON app_transaction (account_id, transaction_date);
CREATE INDEX idx_app_tx_category_date ON app_transaction (category_id, transaction_date);
CREATE INDEX idx_app_tx_user_date ON app_transaction (user_id, transaction_date);
```
> 说明：`TRANSFER` 交易中，`account_id` 存转出账户（仅便于概览展示），完整两端账户以 `app_transfer` 为准。

#### 8. `app_transfer`（转账关联表）
```sql
CREATE TABLE app_transfer (
    id              BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    transaction_id  BIGINT        NOT NULL,
    book_id         BIGINT        NOT NULL,
    from_account_id BIGINT        NOT NULL,
    to_account_id   BIGINT        NOT NULL,
    amount          DECIMAL(18,2) NOT NULL,
    fee_amount      DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_transfer_tx UNIQUE (transaction_id)
);
CREATE INDEX idx_app_transfer_book ON app_transfer (book_id);
CREATE INDEX idx_app_transfer_from ON app_transfer (from_account_id);
CREATE INDEX idx_app_transfer_to ON app_transfer (to_account_id);
```

#### 9. `app_account_ledger`（只追加账户资金流水表）
```sql
CREATE TABLE app_account_ledger (
    id             BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book_id        BIGINT        NOT NULL,
    account_id     BIGINT        NOT NULL,
    transaction_id BIGINT        NULL,
    ledger_type    VARCHAR(30)   NOT NULL,
    direction      VARCHAR(10)   NOT NULL,
    amount         DECIMAL(18,2) NOT NULL,
    currency_code  VARCHAR(8)    NOT NULL DEFAULT 'CNY',
    balance_before DECIMAL(18,2) NOT NULL,
    balance_after  DECIMAL(18,2) NOT NULL,
    remark         VARCHAR(500)  NULL,
    created_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_app_ledger_account_created ON app_account_ledger (account_id, created_at, id);
CREATE INDEX idx_app_ledger_tx ON app_account_ledger (transaction_id);
CREATE INDEX idx_app_ledger_book_account ON app_account_ledger (book_id, account_id);
```

#### 10. `app_operation_log`（操作审计日志表）
```sql
CREATE TABLE app_operation_log (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book_id         BIGINT       NOT NULL,
    user_id         BIGINT       NOT NULL,
    target_type     VARCHAR(40)  NOT NULL,
    target_id       BIGINT       NOT NULL,
    action          VARCHAR(40)  NOT NULL,
    before_snapshot TEXT         NULL,
    after_snapshot  TEXT         NULL,
    reason          VARCHAR(500) NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_app_oplog_target ON app_operation_log (target_type, target_id, created_at);
CREATE INDEX idx_app_oplog_book ON app_operation_log (book_id, created_at);
```

#### 11. `app_idempotency_key`（写请求幂等表）
```sql
CREATE TABLE app_idempotency_key (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id         BIGINT       NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_path    VARCHAR(200) NOT NULL,
    response_status INT          NOT NULL,
    response_body   TEXT         NOT NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_idem_user_key UNIQUE (user_id, idempotency_key)
);
```

#### 12. `app_user_oauth`（第三方账号绑定表）
```sql
CREATE TABLE app_user_oauth (
    id         BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT       NOT NULL,
    provider   VARCHAR(32)  NOT NULL,
    open_id    VARCHAR(128) NOT NULL,
    union_id   VARCHAR(128) NULL,
    nickname   VARCHAR(64)  NULL,
    avatar_url VARCHAR(500) NULL,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_user_oauth_provider_open UNIQUE (provider, open_id)
);
CREATE INDEX idx_app_user_oauth_user ON app_user_oauth (user_id);
```

#### 13. `app_sms_code`（短信验证码表）
```sql
CREATE TABLE app_sms_code (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    phone         VARCHAR(32)  NOT NULL,
    scene         VARCHAR(20)  NOT NULL,
    code_hash     VARCHAR(128) NOT NULL,
    expires_at    DATETIME     NOT NULL,
    used          TINYINT      NOT NULL DEFAULT 0,
    attempt_count INT          NOT NULL DEFAULT 0,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_app_sms_code_phone_scene ON app_sms_code (phone, scene, created_at);
```

> 说明：MySQL 8.0 部署下所有 `updated_at` 字段由 MyBatis-Plus `MetaObjectHandler` 自动填充更新时间戳，确保 MySQL 与 H2 行为完全一致。

### 3.3 新用户注册自动初始化（同事务）
所有新用户创建入口（`POST /api/auth/register`、`POST /api/auth/phone/register` 以及首次 `POST /api/auth/wechat/login`）均在同一数据库事务内调用共享的 `UserBootstrapService.initializeNewUser(Long userId)`，自动初始化：
1. **默认账本**：`我的账本`（`book_type=PERSONAL`、`base_currency=CNY`、`is_default=1`）+ `app_book_member(role=OWNER)`
2. **默认账户（4 个）**：
   - `现金`（`CASH`、`is_default=1`、初始余额 `0.00`）
   - `微信`（`E_WALLET`、初始余额 `0.00`）
   - `支付宝`（`E_WALLET`、初始余额 `0.00`）
   - `银行卡`（`BANK`、初始余额 `0.00`）
3. **默认分类树（对齐原设计方案 10.1 节）**：
   - **支出（10 个一级 + 二级子分类）**：
     - 餐饮：早餐、午餐、晚餐、饮料、零食
     - 住房：房租、水电、物业、维修
     - 交通：公交、地铁、打车、燃油、停车
     - 购物：日用品、衣服、电子产品
     - 娱乐：游戏、电影、旅游、运动
     - 医疗：医疗、药品、体检
     - 教育：学费、培训、书籍
     - 人情：礼金、红包、聚会
     - 通讯：手机、网络、通信
     - 其他：其他消费
   - **收入（6 个一级 + 二级子分类）**：
     - 工资：基本工资、奖金
     - 投资：股票、基金、利息
     - 兼职：兼职、项目收入
     - 经营：营业收入
     - 人情：礼金、红包
     - 其他：其他收入

新建账本时亦复用相同的默认分类初始化服务（可由用户选择是否自动初始化默认账户，默认创建「现金」账户）。

---

## 4. 后端架构、安全认证与核心账务引擎

### 4.1 分层与统一响应
- 分层：`Controller → ApplicationService → DomainService → Mapper`；接口输入用 DTO（Jakarta Bean Validation），输出用 VO，不直接暴露数据库实体。
- 统一响应 `ApiResponse<T>`：
  ```json
  {
    "code": 200,
    "message": "success",
    "data": {},
    "timestamp": 1798000000000
  }
  ```
- 分页响应 `PageResult<T>`：`{ "records": [], "total": 100, "pageNum": 1, "pageSize": 20 }`。
- 错误码映射（HTTP 状态码与 `code` 保持一致）：`400` 参数/业务规则错误、`401` 未认证/令牌无效、`403` 无权限/越权访问、`404` 资源不存在、`409` 状态冲突（重复用户名、已注册手机号、已撤销交易重复操作）、`429` 请求过于频繁（如短信验证码 60 秒频控）、`500` 未预期异常。

### 4.2 认证、Token 轮换与防越权（IDOR）
- 密码哈希：`BCryptPasswordEncoder`。
- Token 策略：
  - **Access Token**：JWT HS256，默认有效期 2 小时（可配置），Claims 仅含 `sub`（`userId`）、`username`、`iat`、`exp`。
  - **Refresh Token**：加密随机串，默认有效期 14 天，仅将 SHA-256 哈希写入 `app_refresh_token`；刷新时验证未撤销且未过期后，标记旧记录 `revoked = 1` 并签发新的 Token 对（Rotation）；退出时撤销当前 Refresh Token。
- **微信一键登录（`WeChatOAuthClient`）**：
  - 通过配置 `chrononote.wechat.mode=mock|oauth` 切换：
    - `oauth`（生产）：调用微信开放平台/公众号 `sns/oauth2/access_token` 与 `sns/userinfo`，以 `code` 换取 `openId`、`unionId`、昵称与头像。
    - `mock`（`local` 与 `test` Profile 默认）：接收前端提交的 `code`（格式如 `mock_wx_<key>`），映射稳定 `openId`，便于无微信商户号环境下完整联调与回归测试。
  - 登录逻辑：按 `(WECHAT, openId)` 查询 `app_user_oauth`。若已绑定则直接登录签发 Token 对（`isNewUser = false`）；若首次登录则在同一事务内创建 `app_user`（`username = "wx_" + shortUuid`，`password_hash = NULL`，默认昵称取微信昵称或「拾光用户」）、写入 `app_user_oauth`、调用 `UserBootstrapService` 初始化默认账本/账户/分类，签发 Token 对（`isNewUser = true`）。
- **手机号注册与登录（`SmsSender`）**：
  - 手机号校验：严格匹配中国大陆 11 位手机号正则 `^1[3-9]\d{9}$`。
  - 验证码发送（`POST /api/auth/sms/send`）：生成 6 位数字验证码，仅将 SHA-256 哈希存入 `app_sms_code`；有效期 5 分钟；同手机号 + 同场景 60 秒内禁止重复发送（返回 `429`）；`REGISTER` 场景若手机号已存在返回 `409`，`LOGIN` 场景若手机号未注册返回 `404`。
  - `SmsSender` 抽象：`local`/`test` Profile 使用 `MockSmsSender` 在日志输出验证码，并在响应中附加 `devCode` 字段（仅非生产 Profile 返回，生产 `mysql` Profile 固定不返回 `devCode` 并对接真实短信网关）。
  - 验证码核销规则：匹配最新一条未过期、未使用（`used = 0`）记录；每次错误 `attempt_count + 1`，累计达到 5 次该验证码立即作废；校验通过立即标记 `used = 1`（单次有效，不可重放）。
  - 手机注册（`POST /api/auth/phone/register`）：校验验证码与密码（6～64 位），自动生成唯一 `username`（`p_<phone>`），保存 BCrypt 密码哈希与手机号，同事务调用 `UserBootstrapService`，签发 Token 对。
  - 手机登录（`POST /api/auth/phone/login`）：按 `loginType` 区分 `SMS_CODE`（手机号 + 验证码）或 `PASSWORD`（手机号 + 密码）校验并签发 Token 对。
- **密码修改（`PUT /api/auth/password`）**：若当前用户为微信一键登录且 `password_hash IS NULL`，允许免填旧密码直接设置初始密码；若已有密码则必须校验旧密码，修改成功后撤销全部历史 Refresh Token。
- **防越权硬性门禁**：
  - `BookAuthorizationService.requireBookAccess(Long userId, Long bookId, MemberRole minRole)` 统一查询 `app_book_member`（确认 `status = 1` 且对应 `app_book.deleted = 0`）。
  - 所有账本、账户、分类、交易、统计、导出接口均通过当前登录 `userId` 调用该校验；任何跨账本/跨用户 `bookId`、`accountId`、`categoryId`、`transactionId` 访问一律拒绝（`403`），并输出脱敏安全告警日志（不记录密码与完整 Token）。

### 4.3 核心账务引擎（`LedgerDomainService`）
**铁律**：除 `LedgerDomainService` 外，禁止任何类更新 `app_account.current_balance` 或写入 `app_account_ledger`。

1. **统一余额不变量**：
   ```
   app_account.current_balance == SUM(amount WHERE direction = 'IN') - SUM(amount WHERE direction = 'OUT')
   ```
2. **账户期初流水**：
   - 新建账户若 `initial_balance != 0`，在同一事务内生成 `OPENING` 流水（`> 0` 记 `IN`，`< 0` 记 `OUT` 且 `amount = initial_balance.abs()`，`balance_before = 0.00`，`balance_after = initial_balance`）。
   - 新建账户 `initial_balance == 0` 时不插入多余 0 额流水，`SUM(IN) - SUM(OUT) == 0.00 == current_balance`。
3. **防死锁行锁策略**：
   - 所有涉及账户余额变动的事务，先收集全部目标 `accountId` 去重并按**升序排序**，逐一执行 `SELECT ... FROM app_account WHERE id = ? AND deleted = 0 FOR UPDATE`。
   - 双向并发转账（A→B 与 B→A）与跨账户编辑均按同一顺序加锁，彻底杜绝死锁与丢失更新。
4. **记账与流水方向**：
   - **EXPENSE**：校验 `amount > 0`、账户启用且属于该账本、分类启用且 `category_type == 'EXPENSE'` 且属于该账本；插入 `app_transaction` + `app_account_ledger(EXPENSE, OUT, amount)`；账户余额 `-amount`。
   - **INCOME**：校验 `amount > 0`、账户启用且属于该账本、分类启用且 `category_type == 'INCOME'` 且属于该账本；插入 `app_transaction` + `app_account_ledger(INCOME, IN, amount)`；账户余额 `+amount`。
   - **TRANSFER**：校验 `fromAccountId != toAccountId`、两账户均启用且属于该账本、`amount > 0`；插入 1 条 `app_transaction(TRANSFER)` + 1 条 `app_transfer` + 2 条流水：`TRANSFER_OUT / OUT`（转出账户 `-amount`）和 `TRANSFER_IN / IN`（转入账户 `+amount`）；**转账不计入收支统计**。
5. **编辑交易（冲正 + 重记）**：
   - 仅 `status == 'ACTIVE'` 且 `deleted == 0` 的交易可编辑。
   - **禁止原地切换交易大类**（`TRANSFER` ↔ `EXPENSE`/`INCOME` 互转返回 `400`，提示删除后重新记录）；允许 `EXPENSE` ↔ `INCOME` 在校验分类类型匹配后原地修改（冲正原流水并按新类型重记），或允许在同类型下改金额/账户/分类/日期/商户/备注。
   - 同事务内升序锁定「原交易涉及账户 ∪ 新交易涉及账户」→ 为原交易对应的每条正向生效流水追加反方向 `REVERSAL` 流水 → 更新 `app_transaction`（及 `app_transfer`）→ 追加新流水 → 记录 `app_operation_log(action='UPDATE', before_snapshot, after_snapshot)`。
   - **重要细节**：为确保多次编辑时只冲正「当前生效的流水」，计算待冲正净额时以该 `transaction_id` 下各账户累计 `IN - OUT` 净影响为准（如某账户当前净影响为 `-100.00`，则冲正流水为 `IN 100.00`），避免重复冲正历史已冲正记录。
6. **删除与撤销交易（冲正，不物理删除）**：
   - 仅 `status == 'ACTIVE'` 且 `deleted == 0` 的交易可执行；否则返回 `409 Conflict`。
   - `DELETE /api/transactions/{id}`：状态改为 `DELETED`、`deleted = 1`；`POST /api/transactions/{id}/reverse`：状态改为 `REVERSED`、`deleted = 0`。
   - 两者均按 `transaction_id` 汇总各账户当前净影响并追加反向 `REVERSAL` 流水恢复余额，同时写入 `app_operation_log`。
7. **余额调整（`ADJUSTMENT`）**：
   - 用户录入实际余额 `actualBalance` 与 `reason`；计算 `diff = actualBalance - currentBalance`。
   - 若 `diff == 0`，直接返回当前账户信息（不产生 0 额流水）；若 `diff != 0`，追加 `ADJUSTMENT` 流水（`diff > 0` 记 `IN`，`diff < 0` 记 `OUT`），更新 `current_balance`，记录 `app_operation_log(action='ADJUST_BALANCE')`。调整流水**不计入收支统计**。
8. **一致性核对（Reconcile）**：
   - 计算 `ledgerCalculatedBalance = SUM(IN) - SUM(OUT)`（按该 `account_id` 全部流水）。
   - 返回 `{ accountId, accountName, snapshotBalance, ledgerCalculatedBalance, diff, consistent }`，其中 `consistent = (diff.compareTo(BigDecimal.ZERO) == 0)`。
9. **幂等控制（`Idempotency-Key`）**：
   - 支持请求头：`Idempotency-Key`（建议 UUID，最大长度 128）。
   - 适用写接口：`POST /api/transactions`、`POST /api/transactions/transfer`、`POST /api/accounts/{id}/adjust`。
   - 同一用户 + 同 `Idempotency-Key` 首次执行时，与业务写入在**同一事务**内将响应写入 `app_idempotency_key`；若并发或重试命中唯一索引冲突，则查询并返回首次持久化的响应体与状态码，确保不生成重复交易与流水。

### 4.4 MVP REST API 清单

| 模块 | 方法与路径 | 说明 |
|---|---|---|
| 认证 | `POST /api/auth/register` | 用户名注册并自动初始化默认账本、4 个默认账户及完整分类树 |
| 认证 | `POST /api/auth/login` | 用户名 + 密码登录，返回 `{ accessToken, refreshToken, expiresIn, user }` |
| 认证 | `GET /api/auth/wechat/config` | 返回 `{ mode: "mock"|"oauth", appId, authorizeUrl }` 供前端触发微信一键登录 |
| 认证 | `POST /api/auth/wechat/login` | 微信一键登录 `{ code, nickname?, avatarUrl? }` → `{ accessToken, refreshToken, expiresIn, isNewUser, user }` |
| 认证 | `POST /api/auth/sms/send` | 发送短信验证码 `{ phone, scene: "REGISTER"|"LOGIN" }`（60s 频控，非生产返回 `devCode`） |
| 认证 | `POST /api/auth/phone/register` | 手机号验证码注册 `{ phone, code, password, nickname? }` → Token 对并初始化默认账本/账户/分类 |
| 认证 | `POST /api/auth/phone/login` | 手机号登录 `{ phone, loginType: "SMS_CODE"|"PASSWORD", code?, password? }` → Token 对 |
| 认证 | `POST /api/auth/refresh` | Refresh Token 轮换刷新 |
| 认证 | `POST /api/auth/logout` | 撤销 Refresh Token |
| 用户 | `GET /api/auth/profile` | 获取当前用户资料 |
| 用户 | `PUT /api/auth/profile` | 修改昵称、手机号、邮箱、时区 |
| 用户 | `PUT /api/auth/password` | 修改密码（微信初始无密码用户可免填旧密码直接设置），并撤销历史 Refresh Token |
| 账本 | `GET /api/books` | 查询当前用户所属全部有效账本 |
| 账本 | `POST /api/books` | 新建个人账本（自动写入 `OWNER` 及默认分类树） |
| 账本 | `PUT /api/books/{id}` | 修改账本名称、类型、描述 |
| 账本 | `DELETE /api/books/{id}` | 软删账本（禁止删除用户唯一账本或默认账本） |
| 账本 | `POST /api/books/{id}/default` | 切换默认账本 |
| 账户 | `GET /api/accounts?bookId=...&includeHidden=false` | 查询账本账户列表及总余额汇总 |
| 账户 | `POST /api/accounts` | 新增账户（非零初始余额自动记 `OPENING` 流水） |
| 账户 | `PUT /api/accounts/{id}` | 修改名称、类型、图标、颜色、隐藏、默认标识（不可直接改余额） |
| 账户 | `PATCH /api/accounts/{id}/status` | 启用 / 停用账户 |
| 账户 | `GET /api/accounts/{id}/ledger` | 分页查询账户资金流水（`created_at DESC, id DESC`） |
| 账户 | `POST /api/accounts/{id}/adjust` | 余额调整（生成 `ADJUSTMENT` 流水，支持 `Idempotency-Key`） |
| 账户 | `GET /api/accounts/{id}/reconcile` | 流水重算与余额快照核对 |
| 分类 | `GET /api/categories?bookId=...&type=...&includeDisabled=false` | 查询分类树（支持按 `EXPENSE`/`INCOME` 过滤） |
| 分类 | `POST /api/categories` | 新增一级/二级分类 |
| 分类 | `PUT /api/categories/{id}` | 修改分类名称、图标、颜色、排序 |
| 分类 | `PATCH /api/categories/{id}/status` | 启停分类（历史引用不物理删除） |
| 交易 | `GET /api/transactions` | 分页组合筛选：`bookId`, `startDate`, `endDate`, `type`, `categoryId`, `accountId`, `minAmount`, `maxAmount`, `keyword`, `includeReversed`, `pageNum`, `pageSize` |
| 交易 | `GET /api/transactions/{id}` | 交易详情（含转账关联信息及 `operationLogs` 审计列表） |
| 交易 | `POST /api/transactions` | 新增支出/收入（支持 `Idempotency-Key`） |
| 交易 | `POST /api/transactions/transfer` | 新增转账（支持 `Idempotency-Key`） |
| 交易 | `PUT /api/transactions/{id}` | 编辑交易（冲正 + 重记 + 审计） |
| 交易 | `DELETE /api/transactions/{id}` | 删除交易（逻辑删除 + 冲正 + 审计） |
| 交易 | `POST /api/transactions/{id}/reverse` | 撤销交易（状态 `REVERSED` + 冲正 + 审计） |
| 统计 | `GET /api/statistics/overview` | `bookId`, `startDate`, `endDate` → `{ totalIncome, totalExpense, balance, savingsRate, transactionCount }` |
| 统计 | `GET /api/statistics/category` | `bookId`, `startDate`, `endDate`, `type` → 分类金额、占比、交易笔数排行（按金额降序，汇总到对应一级分类） |
| 统计 | `GET /api/statistics/trend` | `bookId`, `startDate`, `endDate`, `granularity=DAY|MONTH` → 日/月收入、支出、结余序列 |
| 导出 | `GET /api/export/transactions` | 同账单筛选参数 + `format=csv|xlsx`，流式返回带正确 `Content-Type` 与 `Content-Disposition` 的文件 |

### 4.5 统计与导出规则
- 所有统计查询仅汇总 `status = 'ACTIVE'` 且 `deleted = 0` 的交易。
- **总收入**：`SUM(amount)` where `transaction_type = 'INCOME'`
- **总支出**：`SUM(amount)` where `transaction_type = 'EXPENSE'`
- **结余**：`totalIncome - totalExpense`
- **储蓄率**：若 `totalIncome > 0`，则为 `(totalIncome - totalExpense) / totalIncome * 100`（保留 2 位小数）；若 `totalIncome == 0`，返回 `null`（前端展示「不适用」）。
- **分类统计**：若某交易挂在二级分类，统计结果同时支持按二级分类或向上归集到一级分类展示，MVP 默认向上归集到一级分类并展示二级明细。
- **CSV 导出**：文件开头写入 UTF-8 BOM（`\uFEFF`），并对含逗号/引号/换行/公式前缀（`=`, `+`, `-`, `@`）的文本字段安全转义，避免 Excel 乱码与公式注入。
- **Excel 导出**：使用 EasyExcel 输出 `.xlsx`，列包含：交易编号、交易日期、类型、金额、币种、分类、账户、转入账户、商户、备注、状态。

---

## 5. 前端架构与「拾光记账」视觉体验

### 5.1 视觉规范与无障碍
- **品牌标识**：拾光记账（`ChronoNote`）
- **布局策略**：移动端优先 H5；在视口宽度 `> 480px` 的桌面端自动居中显示 `430px` 宽移动画布，保留精致阴影与边框。
- **色彩令牌（`src/styles/tokens.css`）**：
  - 品牌主色：深海蓝 `#1E4E79` / 拾光蓝 `#2563EB`
  - 拾光点缀：暖金 `#D99B26`
  - 微信主操作色：`#07C160`（专用于「微信一键登录」主按钮）
  - 背景画布：`#F4F6F9`；卡片表面：`#FFFFFF`；分割线：`#E5E7EB`
  - 主文字：`#111827`；次文字：`#6B7280`
  - 语义双标识（颜色 + 符号 + 文字，不仅靠颜色区分）：
    - 收入：`#16A34A` + `+` + 「收入」标签
    - 支出：`#DC2626` + `-` + 「支出」标签
    - 转账：`#2563EB` + `⇄` + 「转账」标签
- **金额排版**：`font-variant-numeric: tabular-nums`，统一千位分隔与 2 位小数；首页与账户页均提供「隐藏金额」隐私开关（`****`），状态持久化在 `localStorage`。

### 5.2 路由与页面设计

| 路由 | 页面组件 | 核心功能 |
|---|---|---|
| `/login` | `LoginView` | 顶部「拾光记账」品牌头图；主入口为醒目的 **「微信一键登录」** 绿色主按钮（`mock` 模式下弹出模拟微信授权弹窗确认，可一键体验；`oauth` 模式下跳转微信授权回跳）；下方提供 **「更多方式」** 入口：切换 **手机登录**（支持短信验证码登录与手机号+密码登录，带 60s 倒计时）、跳转 **手机注册**、以及 **账号密码登录** |
| `/register` | `RegisterView` | 默认展示 **手机注册**（手机号 + 60s 倒计时短信验证码 + 设置密码 + 昵称，注册成功自动登录并进入已初始化的首页），底部提供切换 **账号密码注册** 与返回 **微信一键登录** 入口 |
| `/home` | `HomeView` | 顶部账本与月份切换、隐私开关、收支结余卡片、账户总余额与快捷预览、分类环形图 Top 排行、近期账单（日期分组，点击详情/复制） |
| `/bill` | `BillListView` | 关键词搜索、组合筛选抽屉、日期分组触底分页、导出 CSV/Excel 入口 |
| `/bill/detail/:id` | `BillDetailView` | 交易编号、金额、类型、分类、账户/转账双方、日期、商户、备注、修改审计记录、编辑/删除/复制记账 |
| `/transaction/add` | `TransactionFormView` | 支出/收入/转账三段切换、自研数字键盘、最近分类优先、默认填充、`保存` 与 `再记一笔` |
| `/transaction/edit/:id` | `TransactionFormView` | 加载既有交易编辑保存（锁定交易大类切换提示） |
| `/statistics` | `StatisticsView` | 日/月/年/自定义周期、总览与储蓄率、ECharts 分类环形图 + 占比排行（点击跳转对应账单）、ECharts 收支结余趋势折线/柱状图 |
| `/account` | `AccountListView` | 账户列表与总资产/净余额汇总（负余额柔和警示）、新增/编辑/隐藏/启停 |
| `/account/detail/:id` | `AccountDetailView` | 余额卡片、流水明细分页、余额调整弹窗、一键余额核对结果弹窗 |
| `/book` | `BookManageView` | 账本列表、新增/编辑/切换默认/删除 |
| `/category` | `CategoryManageView` | 支出/收入切换、一二级分类树、新增/编辑/排序/停用启用 |
| `/user` | `UserProfileView` | 用户信息、修改昵称/密码、直达账户/账本/分类/导出、退出登录 |

- **底部 5 Tab 导航（`MobileLayout`）**：`首页` · `账单` · **中央突出 `+ 记账` 圆形按钮** · `统计` · `我的`。二级管理/详情/记账表单页隐藏底部栏并展示顶部返回导航栏。

### 5.3 3～5 秒快速记账交互
- 进入 `/transaction/add` 自动填充：当前选中账本、上次使用的交易类型（记忆于 `localStorage`）、默认账户、当天日期。
- **自研数字键盘（`AmountInput.vue`）**：大字号等宽金额显示，支持 `0-9`、`.`（最多两位小数）、退格、清零，防止移动端系统软键盘遮挡分类区域。
- **分类选择**：优先显示最近使用的分类（基于 `localStorage` 记录），支持点击一级/二级快速选中。
- **防重复提交**：提交瞬间禁用保存按钮，请求头自动附加 `Idempotency-Key: crypto.randomUUID()`（若同一表单失败后重试则复用当前键，成功或点击「再记一笔」后刷新新键）。

### 5.4 Axios 拦截器与状态管理
- 请求拦截器自动附加 `Authorization: Bearer <accessToken>`。
- 响应拦截器遇到 HTTP `401`（非登录/刷新接口）时，通过**单飞 Promise** 调用一次 `/api/auth/refresh`；刷新成功后重放队列中的失败请求，刷新失败则清空会话并跳转 `/login`。

---

## 6. 测试与验收矩阵

### 6.1 后端自动化测试（JUnit 5 + Spring Boot Test + MockMvc + H2 MySQL 模式）
覆盖原设计方案第 20.2 节全部 MVP 验收场景：
1. **注册初始化与登录刷新**：注册自动建默认账本/4 账户/16 大分类树；登录签发 Token；刷新轮换后旧 Refresh Token 失效；退出后不可再刷新。
2. **支出记账**：初始现金 `1000.00`（含 `OPENING` 流水），支出 `100.00` → 现金 `900.00`，支出统计 `+100.00`，流水核对一致。
3. **同账本转账**：银行卡 `5000.00` 转现金 `500.00` → 银行卡 `4500.00`、现金 `500.00`，收支统计不变；同账户转账被拒绝（`400`）。
4. **修改交易冲正**：现金支出 `100.00` 改为银行卡支出 `200.00` → 现金恢复原值、银行卡扣 `200.00`、净支出统计 `200.00`、产生 `REVERSAL` 流水与 `app_operation_log` 前后快照。
5. **删除与撤销交易冲正**：删除/撤销后状态变更、余额恢复、统计归零、重复删除返回 `409`。
6. **余额调整与核对**：调整账户余额生成 `ADJUSTMENT` 流水，不计入收支统计；`reconcile` 返回 `consistent = true, diff = 0.00`。
7. **幂等防重**：相同 `Idempotency-Key` 连续提交两次支出/转账 → 只生成 1 笔交易与对应流水，两次均返回一致交易结果。
8. **并发防死锁与无丢失更新**：多线程并发向同一账户记支出/收入 + 双向并发转账（A→B 与 B→A）→ 完成后账户余额与流水重算值 100% 一致，无死锁异常。
9. **IDOR 越权拦截**：用户 B 访问用户 A 的 `bookId` / `accountId` / `categoryId` / `transactionId` / `statistics` / `export` → 全部返回 `403`。
10. **导出验证**：CSV 导出包含 UTF-8 BOM 与正确记录；Excel 导出为合法 `.xlsx` 可被 EasyExcel 回读且行数金额准确。
11. **微信一键登录**：`GET /api/auth/wechat/config` 返回模式配置；首次 `POST /api/auth/wechat/login` 自动创建用户、`app_user_oauth` 及默认账本/4 账户/16 大分类树并返回 `isNewUser = true`；同 `code`/`openId` 再次登录复用既有用户并返回 `isNewUser = false`；初始无密码微信用户可直接通过 `PUT /api/auth/password` 设置密码。
12. **手机号注册与手机号登录**：`POST /api/auth/sms/send` 校验手机号格式（非法返回 `400`）、60s 频控（重复返回 `429`）、已注册拦截（`409`）；`POST /api/auth/phone/register` 验证验证码并初始化默认账本/账户/分类；验证码用后即废（重放返回 `400`）、连续错 5 次失效；`POST /api/auth/phone/login` 的 `SMS_CODE` 与 `PASSWORD` 两种模式均正常签发 Token 对。

### 6.2 前端质量门禁
- **Vitest 单元测试**：`money.ts`（千位分隔、两位小数、正负号）、`AmountInput` 输入状态机（小数位限制、退格、清零）、`idempotency.ts` 键管理。
- **静态类型检查**：`npx vue-tsc --noEmit` 零错误。
- **生产构建**：`npm run build` 零错误产出 `dist/`。

### 6.3 端到端联调验收
- 本机启动后端（`local` Profile）与前端 Vite 开发服务，验证完整用户路径：注册 → 登录 → 首页查看预置账本与账户 → 快速记支出/收入/转账 → 账单筛选与详情编辑/删除/复制 → 账户流水/调整/核对 → 统计图表与储蓄率 → 导出 CSV/Excel。

---

## 7. 运维与容器部署模板
仓库根目录提供 `docker-compose.yml`（MySQL 8.0 + Spring Boot `mysql` Profile + Nginx 托管前端构建产物并反向代理 `/api`），以及 `.env.example`（JWT 密钥、数据库口令占位示例，以及可选的微信 OAuth `WECHAT_MODE`、`WECHAT_APP_ID`、`WECHAT_APP_SECRET` 与短信网关配置占位，真实密钥不入库）。

---

## 8. 风险与应对
| 风险 | 应对措施 |
|---|---|
| 流水与余额快照不一致 | 所有余额更新收口到 `LedgerDomainService`，强制升序行锁 + 单事务 + `reconcile` 核对接口 + 并发测试 |
| 重复提交产生脏账 | 前端按钮禁用 + UUID `Idempotency-Key`，后端 `app_idempotency_key` 唯一约束 |
| 跨账本越权 | `BookAuthorizationService` 统一在服务层校验成员归属，集成测试逐接口验证 `403` |
| MySQL / H2 语法差异 | Flyway DDL 与 MyBatis XML 均按标准 SQL / 双库兼容语法编写，时间字段由 `MetaObjectHandler` 维护 |
| 历史分类/交易误删 | 分类采用停用不删，交易采用逻辑删除 + 冲正流水 + 审计日志 |
