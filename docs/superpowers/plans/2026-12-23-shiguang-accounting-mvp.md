# 拾光记账（ChronoNote）MVP Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the Stage 1 MVP of 「拾光记账」(ChronoNote) — a mobile-first personal accounting full-stack application covering WeChat one-click login, phone SMS register/login, username auth, multi-book management, accounts with append-only ledger/adjustment/reconciliation, 2-level categories, expense/income/transfer transactions with reversal-based edit/delete/idempotency, bill search/filtering, statistics, and CSV/Excel export.

**Architecture:** Monorepo modular monolith with `backend/` (Spring Boot 3.4, Java 17, MyBatis-Plus 3.5 BOM + `mybatis-plus-spring-boot3-starter` + `mybatis-plus-jsqlparser`, Flyway, Spring Security + JJWT, EasyExcel) and `frontend/` (Vue 3, TypeScript, Vite, Vant 4, Pinia, Vue Router, Axios, ECharts, Vitest). All balance mutations funnel exclusively through `LedgerDomainService` using ascending-ID `SELECT ... FOR UPDATE` locks and append-only `app_account_ledger` entries. Supports MySQL 8.0 (`mysql` profile), file-backed H2 MySQL mode (`local` profile for Docker-less local dev), and in-memory H2 MySQL mode (`test` profile).

**Tech Stack:** Java 17, Maven 3.9, Spring Boot 3.4.3, MyBatis-Plus 3.5.10.1 (`mybatis-plus-bom` + `mybatis-plus-spring-boot3-starter` + `mybatis-plus-jsqlparser`), Flyway 10, JJWT 0.12.6, EasyExcel 4.0.3, H2, MySQL Connector/J, Vue 3.5, TypeScript 5.7, Vite 6, Vant 4.9, Pinia 2.3, Vue Router 4.5, Axios 1.7, ECharts 5.6, Vitest 3.

---

## Global Constraints

- App Name: `拾光记账` (English identifier: `ChronoNote`, Java package: `com.chrononote`).
- Java version locked to `<java.version>17</java.version>` (Maven runs on JDK 17.0.12).
- MyBatis-Plus MUST import `com.baomidou:mybatis-plus-bom:3.5.10.1` and include BOTH `mybatis-plus-spring-boot3-starter` AND `mybatis-plus-jsqlparser`.
- Flyway SQL (`V1__init_mvp_schema.sql`) MUST run cleanly on BOTH MySQL 8.0 (`InnoDB`, `utf8mb4`) and H2 (`MODE=MySQL;DATABASE_TO_LOWER=TRUE`); all `updated_at` timestamps maintained via MyBatis-Plus `MetaObjectHandler`.
- All monetary values MUST use SQL `DECIMAL(18,2)` and Java `BigDecimal` (scale 2, `RoundingMode.HALF_UP`). Never use `float`/`double`. Transaction amounts must be strictly `> 0`. Account balances are allowed to go negative (never block posting on insufficient balance).
- Unified balance invariant: `app_account.current_balance == SUM(IN) - SUM(OUT)` in `app_account_ledger`. Only `LedgerDomainService` may mutate `current_balance` or insert into `app_account_ledger`.
- Deadlock prevention: always lock involved `app_account` rows in strictly ascending `account_id` order with `SELECT ... FOR UPDATE`.
- Book-level IDOR guard: every book/account/category/transaction/statistics/export endpoint MUST call `BookAuthorizationService.requireBookAccess(currentUserId, bookId, MemberRole.OWNER)` and verify entity `bookId == bookId`, returning HTTP `403` on violations.
- Auth rules: WeChat one-click login supports `chrononote.wechat.mode=mock|oauth` (`mock` default in `local`/`test`); SMS supports `^1[3-9]\d{9}$`, 60s rate limit (`429`), 5-min TTL, 5 max failures, single-use, `devCode` returned ONLY on non-prod profiles; passwordless WeChat users can set initial password via `PUT /api/auth/password` without `oldPassword`.
- Vant 4 API: use `showToast`, `showSuccessToast`, `showFailToast`, `showConfirmDialog`, `showDialog` (NOT Vant 3 `Toast()`/`Dialog()`).
- Brand visual tokens: `#1E4E79` / `#2563EB` primary, `#D99B26` warm gold accent, `#07C160` WeChat CTA, `#16A34A` income (`+`/收入), `#DC2626` expense (`-`/支出), `#2563EB` transfer (`⇄`/转账), `tabular-nums`, desktop centered `430px` mobile frame.
- Leave `F:\iwipspace\chrononote\shiguang-jizhang\` untouched and untracked.
- Shell commands run in Windows PowerShell 5.1 (use `;` instead of `&&`).

---

## File Structure Map

### Backend (`backend/`)
- `backend/pom.xml` — Maven build descriptor locking Java 17, Spring Boot 3.4.3, MyBatis-Plus BOM, Flyway, Security, JJWT, EasyExcel, H2, MySQL.
- `backend/src/main/java/com/chrononote/ChronoNoteApplication.java` — Spring Boot entrypoint with `@MapperScan`.
- `backend/src/main/resources/application.yml` — Shared config, server port `8080`, JWT defaults, timezone `Asia/Shanghai`, active profile default `local`.
- `backend/src/main/resources/application-local.yml` — File-backed H2 MySQL mode, `chrononote.wechat.mode=mock`, `chrononote.sms.mock-enabled=true`.
- `backend/src/main/resources/application-mysql.yml` — MySQL 8.0 datasource via env vars, `chrononote.sms.mock-enabled=false`.
- `backend/src/main/resources/db/migration/V1__init_mvp_schema.sql` — 13 MVP tables compatible with MySQL 8.0 and H2 MySQL mode.
- `backend/src/main/java/com/chrononote/common/api/{ApiResponse,PageResult,ErrorCode}.java` — Unified JSON envelope, pagination wrapper, HTTP-aligned error codes.
- `backend/src/main/java/com/chrononote/common/enums/{TransactionType,TransactionStatus,AccountType,LedgerType,LedgerDirection,BookType,MemberRole,OAuthProvider,SmsScene,PhoneLoginType}.java` — Shared domain enums.
- `backend/src/main/java/com/chrononote/common/exception/{BusinessException,GlobalExceptionHandler}.java` — Domain exception and REST exception translator.
- `backend/src/main/java/com/chrononote/common/util/{MoneyUtils,HashUtils,TransactionNoGenerator}.java` — Exact `BigDecimal` helpers, SHA-256 hashing, unique transaction number generator.
- `backend/src/main/java/com/chrononote/config/{MyBatisPlusConfig,JacksonConfig,CorsConfig,OpenApiConfig,SecurityConfig}.java` — Pagination plugin, `MetaObjectHandler` timestamps, Jackson `BigDecimal`/date formatting, CORS, OpenAPI, stateless JWT Security.
- `backend/src/main/java/com/chrononote/security/{CurrentUser,JwtTokenProvider,JwtAuthenticationFilter,BookAuthorizationService}.java` — JWT signing/parsing, authentication filter, book-level IDOR authorization guard.
- `backend/src/main/java/com/chrononote/module/book/{entity/AppBook,entity/AppBookMember,mapper/AppBookMapper,mapper/AppBookMemberMapper,dto/*,vo/*,service/BookService,controller/BookController}.java` — Book CRUD, member rows, default book switching.
- `backend/src/main/java/com/chrononote/module/category/{entity/AppCategory,mapper/AppCategoryMapper,dto/*,vo/*,service/DefaultCategorySeeder,service/CategoryService,controller/CategoryController}.java` — 2-level category tree CRUD, default 16-category seeding, disable-not-delete.
- `backend/src/main/java/com/chrononote/module/auth/{entity/AppUser,AppRefreshToken,AppUserOauth,AppSmsCode; mapper/*; dto/*; vo/*; client/*; sms/*; service/UserBootstrapService,SmsCodeService,AuthService; controller/AuthController}.java` — Username auth, WeChat one-click login (`mock|oauth`), phone SMS register/login, refresh rotation, profile/password, new-user bootstrap.
- `backend/src/main/java/com/chrononote/module/audit/{entity/AppOperationLog,mapper/AppOperationLogMapper,service/OperationLogService}.java` — JSON snapshot audit logging.
- `backend/src/main/java/com/chrononote/module/idempotency/{entity/AppIdempotencyKey,mapper/AppIdempotencyKeyMapper,service/IdempotencyService}.java` — Transactional `Idempotency-Key` response replay.
- `backend/src/main/java/com/chrononote/module/account/{entity/AppAccount,AppAccountLedger; mapper/AppAccountMapper,AppAccountLedgerMapper; dto/*; vo/*; service/LedgerDomainService,AccountService; controller/AccountController}.java` — Account CRUD, append-only ledger engine (sole mutator of `current_balance`), ascending locks, adjustment, reconciliation.
- `backend/src/main/java/com/chrononote/module/transaction/{entity/AppTransaction,AppTransfer; mapper/AppTransactionMapper,AppTransferMapper; dto/*; vo/*; service/TransactionApplicationService; controller/TransactionController}.java` — Expense/income/transfer creation, reversal-based edit/delete/reverse, bill filtering/detail.
- `backend/src/main/java/com/chrononote/module/statistics/{vo/*,service/StatisticsService,controller/StatisticsController}.java` — Overview/savings rate, level-1 rolled-up category ranking, daily/monthly trend.
- `backend/src/main/java/com/chrononote/module/export/{dto/TransactionExcelRow,service/ExportService,controller/ExportController}.java` — UTF-8 BOM CSV (formula-injection safe) and EasyExcel `.xlsx` streaming export.

### Frontend (`frontend/`)
- `frontend/{package.json,tsconfig.json,vite.config.ts,vitest.config.ts,index.html}` — Vue 3 + Vite + Vant 4 + Vitest setup with `/api` proxy to `http://localhost:8080`.
- `frontend/src/{main.ts,App.vue,styles/tokens.css,styles/global.css}` — App bootstrap, Vant 4 CSS, brand tokens, 430px desktop mobile frame.
- `frontend/src/types/{api.ts,domain.ts}` — API envelope and domain DTO/VO interfaces matching backend.
- `frontend/src/utils/{money.ts,date.ts,idempotency.ts,storage.ts,authValidators.ts,amountKeypad.ts}` — Pure testable helpers.
- `frontend/src/api/{http.ts,auth.ts,book.ts,account.ts,category.ts,transaction.ts,statistics.ts,export.ts}` — Axios client with single-flight refresh and typed API modules.
- `frontend/src/stores/{user.ts,book.ts,account.ts,category.ts}` — Pinia stores.
- `frontend/src/router/index.ts` — Route table and auth guard.
- `frontend/src/layouts/MobileLayout.vue` — 5-tab mobile bottom nav with elevated center `+ 记账` button.
- `frontend/src/components/{PrivacyAmount.vue,AmountInput.vue,CategoryPicker.vue,AccountPicker.vue,TransactionItem.vue}` — Reusable mobile accounting UI components.
- `frontend/src/views/auth/{LoginView.vue,RegisterView.vue}` — WeChat one-click login + More Methods (phone login/register, account login).
- `frontend/src/views/home/HomeView.vue` — Dashboard with overview, account preview, ECharts donut, recent grouped bills.
- `frontend/src/views/transaction/TransactionFormView.vue` — Quick-entry add/edit/copy form with custom numeric keypad.
- `frontend/src/views/bill/{BillListView.vue,BillDetailView.vue}` — Filtered paginated bill list with export and detail/audit/edit/delete/copy.
- `frontend/src/views/statistics/StatisticsView.vue` — Period switcher, overview/savings rate, ECharts donut & trend chart.
- `frontend/src/views/account/{AccountListView.vue,AccountDetailView.vue}` — Account management, ledger list, balance adjust, reconcile.
- `frontend/src/views/book/BookManageView.vue` — Multi-book CRUD and default switch.
- `frontend/src/views/category/CategoryManageView.vue` — 2-level category tree CRUD, sort, enable/disable.
- `frontend/src/views/user/UserProfileView.vue` — Profile edit, password set/change, management shortcuts, logout.

### Deployment & Docs
- `docker-compose.yml`, `.env.example`, `backend/Dockerfile`, `frontend/Dockerfile`, `frontend/nginx.conf`, `README.md`.

---

## Task 1: Backend Scaffold, Flyway 13-Table Schema & Common Utilities

**Files:**
- Create: `backend/pom.xml`
- Create: `backend/src/main/java/com/chrononote/ChronoNoteApplication.java`
- Create: `backend/src/main/resources/application.yml`
- Create: `backend/src/main/resources/application-local.yml`
- Create: `backend/src/main/resources/application-mysql.yml`
- Create: `backend/src/test/resources/application-test.yml`
- Create: `backend/src/main/resources/db/migration/V1__init_mvp_schema.sql`
- Create: `backend/src/main/java/com/chrononote/common/api/ErrorCode.java`
- Create: `backend/src/main/java/com/chrononote/common/api/ApiResponse.java`
- Create: `backend/src/main/java/com/chrononote/common/api/PageResult.java`
- Create: `backend/src/main/java/com/chrononote/common/enums/TransactionType.java`
- Create: `backend/src/main/java/com/chrononote/common/enums/TransactionStatus.java`
- Create: `backend/src/main/java/com/chrononote/common/enums/AccountType.java`
- Create: `backend/src/main/java/com/chrononote/common/enums/LedgerType.java`
- Create: `backend/src/main/java/com/chrononote/common/enums/LedgerDirection.java`
- Create: `backend/src/main/java/com/chrononote/common/enums/BookType.java`
- Create: `backend/src/main/java/com/chrononote/common/enums/MemberRole.java`
- Create: `backend/src/main/java/com/chrononote/common/enums/OAuthProvider.java`
- Create: `backend/src/main/java/com/chrononote/common/enums/SmsScene.java`
- Create: `backend/src/main/java/com/chrononote/common/enums/PhoneLoginType.java`
- Create: `backend/src/main/java/com/chrononote/common/exception/BusinessException.java`
- Create: `backend/src/main/java/com/chrononote/common/exception/GlobalExceptionHandler.java`
- Create: `backend/src/main/java/com/chrononote/common/util/MoneyUtils.java`
- Create: `backend/src/main/java/com/chrononote/common/util/HashUtils.java`
- Create: `backend/src/main/java/com/chrononote/common/util/TransactionNoGenerator.java`
- Create: `backend/src/main/java/com/chrononote/config/MyBatisPlusConfig.java`
- Create: `backend/src/main/java/com/chrononote/config/JacksonConfig.java`
- Create: `backend/src/main/java/com/chrononote/config/CorsConfig.java`
- Create: `backend/src/main/java/com/chrononote/config/OpenApiConfig.java`
- Test: `backend/src/test/java/com/chrononote/SchemaAndCommonTest.java`

**Interfaces:**
- Produces:
  - `ApiResponse.ok(T data)`, `ApiResponse.ok()`, `ApiResponse.error(int code, String message)`
  - `PageResult.of(List<T> records, long total, long pageNum, long pageSize)`
  - `BusinessException(ErrorCode code, String message)` (plus `BusinessException(int code, String message)`)
  - `MoneyUtils.scale(BigDecimal value) -> BigDecimal` (scale 2, `HALF_UP`), `MoneyUtils.requirePositive(BigDecimal value, String fieldName) -> BigDecimal`, `MoneyUtils.zero() -> BigDecimal` (`0.00`), `MoneyUtils.format(BigDecimal value) -> String`
  - `HashUtils.sha256(String raw) -> String`
  - `TransactionNoGenerator.next() -> String` (prefix `TX` + timestamp + random hex, unique)
  - All 13 Flyway tables in `V1__init_mvp_schema.sql`.

- [ ] **Step 1: Write `backend/pom.xml`, `application*.yml`, `V1__init_mvp_schema.sql`, and failing test `SchemaAndCommonTest.java`**

```xml
<!-- backend/pom.xml -->
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>3.4.3</version>
        <relativePath/>
    </parent>

    <groupId>com.chrononote</groupId>
    <artifactId>chrononote-backend</artifactId>
    <version>1.0.0-SNAPSHOT</version>
    <name>chrononote-backend</name>
    <description>拾光记账 ChronoNote Backend MVP</description>

    <properties>
        <java.version>17</java.version>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
        <mybatis-plus.version>3.5.10.1</mybatis-plus.version>
        <jjwt.version>0.12.6</jjwt.version>
        <easyexcel.version>4.0.3</easyexcel.version>
        <springdoc.version>2.8.5</springdoc.version>
    </properties>

    <dependencyManagement>
        <dependencies>
            <dependency>
                <groupId>com.baomidou</groupId>
                <artifactId>mybatis-plus-bom</artifactId>
                <version>${mybatis-plus.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
        </dependencies>
    </dependencyManagement>

    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-security</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-validation</artifactId>
        </dependency>
        <dependency>
            <groupId>com.baomidou</groupId>
            <artifactId>mybatis-plus-spring-boot3-starter</artifactId>
        </dependency>
        <dependency>
            <groupId>com.baomidou</groupId>
            <artifactId>mybatis-plus-jsqlparser</artifactId>
        </dependency>
        <dependency>
            <groupId>org.flywaydb</groupId>
            <artifactId>flyway-core</artifactId>
        </dependency>
        <dependency>
            <groupId>org.flywaydb</groupId>
            <artifactId>flyway-mysql</artifactId>
        </dependency>
        <dependency>
            <groupId>com.mysql</groupId>
            <artifactId>mysql-connector-j</artifactId>
            <scope>runtime</scope>
        </dependency>
        <dependency>
            <groupId>com.h2database</groupId>
            <artifactId>h2</artifactId>
            <scope>runtime</scope>
        </dependency>
        <dependency>
            <groupId>io.jsonwebtoken</groupId>
            <artifactId>jjwt-api</artifactId>
            <version>${jjwt.version}</version>
        </dependency>
        <dependency>
            <groupId>io.jsonwebtoken</groupId>
            <artifactId>jjwt-impl</artifactId>
            <version>${jjwt.version}</version>
            <scope>runtime</scope>
        </dependency>
        <dependency>
            <groupId>io.jsonwebtoken</groupId>
            <artifactId>jjwt-jackson</artifactId>
            <version>${jjwt.version}</version>
            <scope>runtime</scope>
        </dependency>
        <dependency>
            <groupId>com.alibaba</groupId>
            <artifactId>easyexcel</artifactId>
            <version>${easyexcel.version}</version>
        </dependency>
        <dependency>
            <groupId>org.springdoc</groupId>
            <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
            <version>${springdoc.version}</version>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.security</groupId>
            <artifactId>spring-security-test</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
            </plugin>
        </plugins>
    </build>
</project>
```

Write `application.yml`, `application-local.yml`, `application-mysql.yml`, and `application-test.yml`:
- `application.yml`:
  ```yaml
  server:
    port: 8080
  spring:
    application:
      name: chrononote-backend
    profiles:
      active: ${SPRING_PROFILES_ACTIVE:local}
    jackson:
      time-zone: Asia/Shanghai
      date-format: yyyy-MM-dd HH:mm:ss
    flyway:
      enabled: true
      locations: classpath:db/migration
      baseline-on-migrate: true
  mybatis-plus:
    configuration:
      map-underscore-to-camel-case: true
    global-config:
      banner: false
      db-config:
        logic-delete-field: deleted
        logic-delete-value: 1
        logic-not-delete-value: 0
  chrononote:
    jwt:
      secret: ${JWT_SECRET:ChronoNoteLocalDevSecretKeyMustBeAtLeast32BytesLong2026!}
      access-token-ttl-seconds: ${JWT_ACCESS_TTL:7200}
      refresh-token-ttl-seconds: ${JWT_REFRESH_TTL:1209600}
    wechat:
      mode: ${WECHAT_MODE:mock}
      app-id: ${WECHAT_APP_ID:mock_app_id}
      app-secret: ${WECHAT_APP_SECRET:}
      redirect-uri: ${WECHAT_REDIRECT_URI:http://localhost:5173/login}
    sms:
      mock-enabled: ${SMS_MOCK_ENABLED:true}
      expose-dev-code: ${SMS_EXPOSE_DEV_CODE:true}
      ttl-seconds: 300
      cooldown-seconds: 60
      max-attempts: 5
  ```
- `application-local.yml`: H2 file DB `jdbc:h2:file:./data/chrononote;MODE=MySQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE;DEFAULT_NULL_ORDERING=HIGH`, `driver-class-name: org.h2.Driver`, `username: sa`, `password: ""`, `chrononote.wechat.mode: mock`, `chrononote.sms.mock-enabled: true`, `chrononote.sms.expose-dev-code: true`.
- `application-mysql.yml`: `url: jdbc:mysql://${DB_HOST:localhost}:${DB_PORT:3306}/${DB_NAME:chrononote}?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true`, `username: ${DB_USER:chrononote}`, `password: ${DB_PASSWORD:chrononote}`, `chrononote.wechat.mode: ${WECHAT_MODE:oauth}`, `chrononote.sms.mock-enabled: false`, `chrononote.sms.expose-dev-code: false`.
- `application-test.yml`: H2 in-memory DB `jdbc:h2:mem:chrononote_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1`, `chrononote.wechat.mode: mock`, `chrononote.sms.mock-enabled: true`, `chrononote.sms.expose-dev-code: true`.

Write `V1__init_mvp_schema.sql` with all 13 `CREATE TABLE` statements and indexes copied verbatim from Section 3.2 of `docs/superpowers/specs/2026-12-23-shiguang-accounting-mvp-design.md` (`app_user`, `app_refresh_token`, `app_book`, `app_book_member`, `app_account`, `app_category`, `app_transaction`, `app_transfer`, `app_account_ledger`, `app_operation_log`, `app_idempotency_key`, `app_user_oauth`, `app_sms_code`). Note: `app_user.password_hash` is `NULL`, `uk_app_user_phone UNIQUE (phone)` is defined.

Write failing test `backend/src/test/java/com/chrononote/SchemaAndCommonTest.java`:
```java
package com.chrononote;

import com.chrononote.common.exception.BusinessException;
import com.chrononote.common.util.HashUtils;
import com.chrononote.common.util.MoneyUtils;
import com.chrononote.common.util.TransactionNoGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class SchemaAndCommonTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayCreatesAll13MvpTables() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT LOWER(TABLE_NAME) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'public'",
                String.class
        );
        List<String> expected = List.of(
                "app_user", "app_refresh_token", "app_book", "app_book_member",
                "app_account", "app_category", "app_transaction", "app_transfer",
                "app_account_ledger", "app_operation_log", "app_idempotency_key",
                "app_user_oauth", "app_sms_code"
        );
        for (String name : expected) {
            assertTrue(tables.contains(name), "Missing table: " + name);
        }
    }

    @Test
    void moneyUtilsEnforcesScaleAndPositiveValidation() {
        assertEquals(new BigDecimal("12.35"), MoneyUtils.scale(new BigDecimal("12.345")));
        assertEquals(new BigDecimal("0.00"), MoneyUtils.zero());
        assertEquals(new BigDecimal("100.50"), MoneyUtils.requirePositive(new BigDecimal("100.5"), "amount"));
        assertThrows(BusinessException.class, () -> MoneyUtils.requirePositive(BigDecimal.ZERO, "amount"));
        assertThrows(BusinessException.class, () -> MoneyUtils.requirePositive(new BigDecimal("-1.00"), "amount"));
    }

    @Test
    void hashAndTransactionNoGeneratorProduceValidOutputs() {
        String h1 = HashUtils.sha256("123456");
        assertEquals(64, h1.length());
        assertEquals(h1, HashUtils.sha256("123456"));
        Set<String> nos = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            String no = TransactionNoGenerator.next();
            assertTrue(no.startsWith("TX"));
            assertTrue(nos.add(no), "Duplicate tx no: " + no);
        }
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -f backend/pom.xml test -Dtest=SchemaAndCommonTest`
Expected: FAIL (compilation error — `ChronoNoteApplication`, `MoneyUtils`, `HashUtils`, `TransactionNoGenerator`, `BusinessException` do not exist yet).

- [ ] **Step 3: Implement `ChronoNoteApplication`, common API/enums/exceptions/utils, and Spring configs**

- `ChronoNoteApplication.java`: `@SpringBootApplication`, `@MapperScan("com.chrononote.**.mapper")`.
- `ErrorCode.java`: `SUCCESS(200, "success")`, `BAD_REQUEST(400, "请求参数错误")`, `UNAUTHORIZED(401, "未登录或令牌已过期")`, `FORBIDDEN(403, "无权访问该资源")`, `NOT_FOUND(404, "资源不存在")`, `CONFLICT(409, "操作冲突")`, `TOO_MANY_REQUESTS(429, "请求过于频繁")`, `INTERNAL_ERROR(500, "服务器内部错误")`.
- `ApiResponse.java`: `{ int code; String message; T data; long timestamp; }` with `ok(T)`, `ok()`, `error(int, String)`.
- `PageResult.java`: `{ List<T> records; long total; long pageNum; long pageSize; }`.
- All 10 enums: exact values from spec Section 3.1.
- `BusinessException.java`: extends `RuntimeException` with `int code`.
- `GlobalExceptionHandler.java`: `@RestControllerAdvice` handling `BusinessException`, `MethodArgumentNotValidException`, `ConstraintViolationException`, `HttpMessageNotReadableException`, `MissingServletRequestParameterException`, `AccessDeniedException`, and fallback `Exception` (returning `ResponseEntity.status(code).body(ApiResponse.error(code, msg))`).
- `MoneyUtils.java`: `scale(BigDecimal)` (`setScale(2, RoundingMode.HALF_UP)`), `zero()`, `requirePositive(BigDecimal, String)`, `format(BigDecimal)` (`toPlainString()`).
- `HashUtils.java`: SHA-256 hex digest using `MessageDigest.getInstance("SHA-256")`.
- `TransactionNoGenerator.java`: `"TX" + DateTimeFormatter("yyyyMMddHHmmss").format(now) + UUID random 10 hex uppercase`.
- `MyBatisPlusConfig.java`: `MybatisPlusInterceptor` with `PaginationInnerInterceptor(DbType.MYSQL)` (works on H2 MySQL mode too) AND `MetaObjectHandler` filling `createdAt` and `updatedAt` with `LocalDateTime.now()`.
- `JacksonConfig.java`: customizes `ObjectMapper` to register `BigDecimal` serializer producing exact 2-decimal JSON strings (or `MoneyUtils.format` when scale >= 0 so JSON金额永远精确到2位如 `"100.00"`), and `JavaTimeModule` with `yyyy-MM-dd HH:mm:ss` / `yyyy-MM-dd`.
- `CorsConfig.java`: allows `http://localhost:5173`, `http://127.0.0.1:5173`, credentials, all headers including `Authorization` and `Idempotency-Key`.
- `OpenApiConfig.java`: title `拾光记账 (ChronoNote) API`, Bearer JWT security scheme.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -f backend/pom.xml test -Dtest=SchemaAndCommonTest`
Expected: `Tests run: 3, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.

- [ ] **Step 5: Commit**

```powershell
git add backend/pom.xml backend/src/
git commit -m "feat(backend): scaffold Spring Boot 3.4 project, Flyway 13-table schema, and common utilities"
```

---

## Task 2: Security, JWT/Refresh Rotation, UserBootstrap & Auth (WeChat One-Click + Phone SMS/Password + Username)

**Files:**
- Create: `backend/src/main/java/com/chrononote/security/CurrentUser.java`
- Create: `backend/src/main/java/com/chrononote/security/JwtTokenProvider.java`
- Create: `backend/src/main/java/com/chrononote/security/JwtAuthenticationFilter.java`
- Create: `backend/src/main/java/com/chrononote/security/BookAuthorizationService.java`
- Create: `backend/src/main/java/com/chrononote/config/SecurityConfig.java`
- Create: `backend/src/main/java/com/chrononote/module/book/entity/AppBook.java`
- Create: `backend/src/main/java/com/chrononote/module/book/entity/AppBookMember.java`
- Create: `backend/src/main/java/com/chrononote/module/book/mapper/AppBookMapper.java`
- Create: `backend/src/main/java/com/chrononote/module/book/mapper/AppBookMemberMapper.java`
- Create: `backend/src/main/java/com/chrononote/module/account/entity/AppAccount.java`
- Create: `backend/src/main/java/com/chrononote/module/account/mapper/AppAccountMapper.java`
- Create: `backend/src/main/java/com/chrononote/module/category/entity/AppCategory.java`
- Create: `backend/src/main/java/com/chrononote/module/category/mapper/AppCategoryMapper.java`
- Create: `backend/src/main/java/com/chrononote/module/category/service/DefaultCategorySeeder.java`
- Create: `backend/src/main/java/com/chrononote/module/auth/entity/{AppUser,AppRefreshToken,AppUserOauth,AppSmsCode}.java`
- Create: `backend/src/main/java/com/chrononote/module/auth/mapper/{AppUserMapper,AppRefreshTokenMapper,AppUserOauthMapper,AppSmsCodeMapper}.java`
- Create: `backend/src/main/java/com/chrononote/module/auth/dto/{RegisterRequest,LoginRequest,RefreshTokenRequest,LogoutRequest,WeChatLoginRequest,SmsSendRequest,PhoneRegisterRequest,PhoneLoginRequest,UpdateProfileRequest,ChangePasswordRequest}.java`
- Create: `backend/src/main/java/com/chrononote/module/auth/vo/{UserVO,AuthTokenVO,WeChatConfigVO,SmsSendVO}.java`
- Create: `backend/src/main/java/com/chrononote/module/auth/client/{WeChatUserInfo,WeChatOAuthClient,MockWeChatOAuthClient,HttpWeChatOAuthClient}.java`
- Create: `backend/src/main/java/com/chrononote/module/auth/sms/{SmsSender,MockSmsSender}.java`
- Create: `backend/src/main/java/com/chrononote/module/auth/service/{UserBootstrapService,SmsCodeService,AuthService}.java`
- Create: `backend/src/main/java/com/chrononote/module/auth/controller/AuthController.java`
- Test: `backend/src/test/java/com/chrononote/module/auth/AuthIntegrationTest.java`

**Interfaces:**
- Consumes: `ApiResponse`, `BusinessException`, `ErrorCode`, `HashUtils`, `BookType`, `MemberRole`, `AccountType`, `OAuthProvider`, `SmsScene`, `PhoneLoginType`.
- Produces:
  - `CurrentUser` (`Long userId()`, `String username()`) extracted via `SecurityUtils` / `@AuthenticationPrincipal CurrentUser`
  - `BookAuthorizationService.requireBookAccess(Long userId, Long bookId, MemberRole minRole) -> AppBookMember` (throws `403` + logs warn on violation)
  - `DefaultCategorySeeder.seedDefaultCategories(Long bookId) -> void` (seeds all 10 expense + 6 income level-1 categories and their level-2 children from spec Section 3.3)
  - `UserBootstrapService.initializeNewUser(Long userId) -> Long` (returns default `bookId`; creates `我的账本`, `OWNER` member, 4 accounts `现金`/`微信`/`支付宝`/`银行卡` at `0.00`, calls `DefaultCategorySeeder`)
  - REST endpoints:
    - `POST /api/auth/register`
    - `POST /api/auth/login`
    - `GET /api/auth/wechat/config`
    - `POST /api/auth/wechat/login`
    - `POST /api/auth/sms/send`
    - `POST /api/auth/phone/register`
    - `POST /api/auth/phone/login`
    - `POST /api/auth/refresh`
    - `POST /api/auth/logout`
    - `GET /api/auth/profile`, `PUT /api/auth/profile`, `PUT /api/auth/password`

- [ ] **Step 1: Write failing integration test `AuthIntegrationTest.java`**

```java
package com.chrononote.module.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void usernameRegisterLoginRefreshRotationAndLogout() throws Exception {
        String regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"Pass1234\",\"nickname\":\"Alice\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        JsonNode regData = objectMapper.readTree(regRes).get("data");
        String refresh1 = regData.get("refreshToken").asText();

        String refRes = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String refresh2 = objectMapper.readTree(refRes).get("data").get("refreshToken").asText();
        assertNotEquals(refresh1, refresh2);

        // Old rotated refresh token must fail
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh2 + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh2 + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void weChatOneClickLoginBootstrapsOnceAndAllowsSettingInitialPassword() throws Exception {
        mockMvc.perform(get("/api/auth/wechat/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mode").value("mock"));

        String first = mockMvc.perform(post("/api/auth/wechat/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"mock_wx_user1\",\"nickname\":\"拾光微信用户\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isNewUser").value(true))
                .andExpect(jsonPath("$.data.user.hasPassword").value(false))
                .andReturn().getResponse().getContentAsString();
        String accessToken = objectMapper.readTree(first).get("data").get("accessToken").asText();
        long userId = objectMapper.readTree(first).get("data").get("user").get("id").asLong();

        String second = mockMvc.perform(post("/api/auth/wechat/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"mock_wx_user1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isNewUser").value(false))
                .andReturn().getResponse().getContentAsString();
        assertEquals(userId, objectMapper.readTree(second).get("data").get("user").get("id").asLong());

        // Passwordless WeChat user sets initial password without oldPassword
        mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"NewPass123\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/profile")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasPassword").value(true));
    }

    @Test
    void phoneSmsRegisterAndLoginEnforceFormatCooldownReplayAndMaxAttempts() throws Exception {
        // Invalid phone
        mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"12345\",\"scene\":\"REGISTER\"}"))
                .andExpect(status().isBadRequest());

        // Send register SMS
        String smsRes = mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"scene\":\"REGISTER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.devCode").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String code = objectMapper.readTree(smsRes).get("data").get("devCode").asText();

        // 60s cooldown -> 429
        mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"scene\":\"REGISTER\"}"))
                .andExpect(status().isTooManyRequests());

        // Register with phone + SMS code
        mockMvc.perform(post("/api/auth/phone/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"code\":\"" + code + "\",\"password\":\"PhonePass1\",\"nickname\":\"手机用户\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());

        // Already registered -> 409
        mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"scene\":\"REGISTER\"}"))
                .andExpect(status().isConflict());

        // Login unregistered phone -> 404
        mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13900139000\",\"scene\":\"LOGIN\"}"))
                .andExpect(status().isNotFound());

        // Phone password login
        mockMvc.perform(post("/api/auth/phone/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"loginType\":\"PASSWORD\",\"password\":\"PhonePass1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());

        // Send login SMS and verify code replay rejection
        String loginSms = mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"scene\":\"LOGIN\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String loginCode = objectMapper.readTree(loginSms).get("data").get("devCode").asText();

        mockMvc.perform(post("/api/auth/phone/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"loginType\":\"SMS_CODE\",\"code\":\"" + loginCode + "\"}"))
                .andExpect(status().isOk());

        // Replay same code -> 400
        mockMvc.perform(post("/api/auth/phone/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"loginType\":\"SMS_CODE\",\"code\":\"" + loginCode + "\"}"))
                .andExpect(status().isBadRequest());
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -f backend/pom.xml test -Dtest=AuthIntegrationTest`
Expected: FAIL (classes not created yet).

- [ ] **Step 3: Implement security, base entities/mappers, `DefaultCategorySeeder`, `UserBootstrapService`, `WeChatOAuthClient` (`mock|oauth`), `SmsCodeService` + `MockSmsSender`, `AuthService`, and `AuthController`**

Key implementation rules:
- `SecurityConfig`: stateless session, CSRF disabled, permit `/api/auth/register`, `/api/auth/login`, `/api/auth/wechat/config`, `/api/auth/wechat/login`, `/api/auth/sms/send`, `/api/auth/phone/register`, `/api/auth/phone/login`, `/api/auth/refresh`, `/api/auth/logout`, `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`; all other `/api/**` require JWT auth. Custom `AuthenticationEntryPoint` returns HTTP `401` with `ApiResponse.error(401, "未登录或令牌已过期")` JSON.
- `JwtTokenProvider`: HS256 signing key derived from `chrononote.jwt.secret` bytes; claims `sub = userId.toString()`, `username`.
- `BookAuthorizationService`: checks `app_book` exists & `deleted == 0` and `app_book_member` has active row for `(bookId, userId)` with sufficient role rank (`OWNER=4 > ADMIN=3 > MEMBER=2 > VIEWER=1`); logs `WARN` with `userId` and `bookId` (no secrets) and throws `BusinessException(ErrorCode.FORBIDDEN, ...)`.
- `SmsCodeService`: regex `^1[3-9]\d{9}$`; checks cooldown (latest row within 60s -> `429`); stores SHA-256 hash in `app_sms_code`; `verifyAndConsume` checks expiry (5 min), `used == 0`, `attempt_count < 5`; on mismatch increments `attempt_count` (and marks `used = 1` when reaching 5) using `REQUIRES_NEW` or direct update before throwing `400` so the failed attempt count persists even when registration/login fails!
- `MockWeChatOAuthClient`: derives deterministic `openId = "mock_openid_" + HashUtils.sha256(code).substring(0, 16)`.
- `HttpWeChatOAuthClient`: uses `RestClient` to call `https://api.weixin.qq.com/sns/oauth2/access_token` and `sns/userinfo` when `chrononote.wechat.mode=oauth`.
- `AuthService.changePassword`: if `user.passwordHash == null`, allow omitting `oldPassword`; otherwise require matching `oldPassword`; revoke all refresh tokens for `userId`.
- `UserVO` includes `hasPassword` boolean (derived from `passwordHash != null && !passwordHash.isBlank()`), NEVER exposes `passwordHash`.

- [ ] **Step 4: Run test to verify it passes (plus add a test for 5 wrong SMS attempts in `AuthIntegrationTest`)**

Run: `mvn -f backend/pom.xml test -Dtest=AuthIntegrationTest`
Expected: All tests in `AuthIntegrationTest` PASS (`BUILD SUCCESS`).

- [ ] **Step 5: Commit**

```powershell
git add backend/src/
git commit -m "feat(backend): add JWT auth, WeChat one-click login, phone SMS auth, and user bootstrap"
```

---

## Task 3: Book & Category Management + IDOR Guard

**Files:**
- Create: `backend/src/main/java/com/chrononote/module/book/dto/{BookCreateRequest,BookUpdateRequest}.java`
- Create: `backend/src/main/java/com/chrononote/module/book/vo/BookVO.java`
- Create: `backend/src/main/java/com/chrononote/module/book/service/BookService.java`
- Create: `backend/src/main/java/com/chrononote/module/book/controller/BookController.java`
- Create: `backend/src/main/java/com/chrononote/module/category/dto/{CategoryCreateRequest,CategoryUpdateRequest,CategoryStatusRequest}.java`
- Create: `backend/src/main/java/com/chrononote/module/category/vo/CategoryVO.java`
- Create: `backend/src/main/java/com/chrononote/module/category/service/CategoryService.java`
- Create: `backend/src/main/java/com/chrononote/module/category/controller/CategoryController.java`
- Test: `backend/src/test/java/com/chrononote/module/book/BookAndCategoryIntegrationTest.java`

**Interfaces:**
- Consumes: `BookAuthorizationService`, `DefaultCategorySeeder`, `AppBookMapper`, `AppBookMemberMapper`, `AppAccountMapper`, `AppCategoryMapper`, `CurrentUser`.
- Produces:
  - `GET /api/books`, `POST /api/books`, `PUT /api/books/{id}`, `DELETE /api/books/{id}`, `POST /api/books/{id}/default`
  - `GET /api/categories?bookId=&type=&includeDisabled=false`, `POST /api/categories`, `PUT /api/categories/{id}`, `PATCH /api/categories/{id}/status`

- [ ] **Step 1: Write failing integration test `BookAndCategoryIntegrationTest.java`**

Tests to include:
- User A registers -> `GET /api/books` returns 1 default book `我的账本`; `GET /api/categories?bookId={b}&type=EXPENSE` returns 10 level-1 expense categories with children; `type=INCOME` returns 6 level-1 income categories.
- User A cannot delete sole default book (`400`).
- User A creates second book (`旅行账本`), switches default to it, can delete previous non-default book.
- User A creates level-1 & level-2 category, updates name/sort, disables category (`PATCH /status` with `status=0`), verifying it disappears when `includeDisabled=false` and remains when `includeDisabled=true`.
- User B attempts `PUT /api/books/{userABookId}`, `GET /api/categories?bookId={userABookId}`, `PATCH /api/categories/{userACatId}/status` -> ALL return `403`.

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -f backend/pom.xml test -Dtest=BookAndCategoryIntegrationTest`
Expected: FAIL (controllers/services not implemented yet).

- [ ] **Step 3: Implement `BookService`, `BookController`, `CategoryService`, `CategoryController`**

Key rules:
- `BookService.createBook`: creates `app_book`, inserts `app_book_member(OWNER)`, creates default `现金` (`CASH`, `0.00`, `is_default=1`) account, calls `defaultCategorySeeder.seedDefaultCategories(bookId)`.
- `BookService.deleteBook`: forbids deleting if it is the user's only active book OR `is_default == 1` (`400`).
- `CategoryService.listTree`: builds parent -> `children` tree sorted by `sort_no ASC, id ASC`.
- `CategoryService.create`: if `parentId > 0`, validates parent exists in the same `bookId`, has same `categoryType`, and has `parent.parentId == 0` (enforce max 2 levels).

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -f backend/pom.xml test -Dtest=BookAndCategoryIntegrationTest`
Expected: PASS (`BUILD SUCCESS`).

- [ ] **Step 5: Commit**

```powershell
git add backend/src/
git commit -m "feat(backend): add book and 2-level category management with IDOR guards"
```

---

## Task 4: Audit Log, Idempotency Service, Account Management & Append-Only Ledger Core

**Files:**
- Create: `backend/src/main/java/com/chrononote/module/audit/entity/AppOperationLog.java`
- Create: `backend/src/main/java/com/chrononote/module/audit/mapper/AppOperationLogMapper.java`
- Create: `backend/src/main/java/com/chrononote/module/audit/service/OperationLogService.java`
- Create: `backend/src/main/java/com/chrononote/module/idempotency/entity/AppIdempotencyKey.java`
- Create: `backend/src/main/java/com/chrononote/module/idempotency/mapper/AppIdempotencyKeyMapper.java`
- Create: `backend/src/main/java/com/chrononote/module/idempotency/service/IdempotencyService.java`
- Create: `backend/src/main/java/com/chrononote/module/account/entity/AppAccountLedger.java`
- Create: `backend/src/main/java/com/chrononote/module/account/mapper/AppAccountLedgerMapper.java`
- Create: `backend/src/main/java/com/chrononote/module/account/dto/{AccountCreateRequest,AccountUpdateRequest,AccountStatusRequest,AccountAdjustRequest}.java`
- Create: `backend/src/main/java/com/chrononote/module/account/vo/{AccountVO,AccountSummaryVO,AccountLedgerVO,ReconcileResultVO}.java`
- Create: `backend/src/main/java/com/chrononote/module/account/service/LedgerDomainService.java`
- Create: `backend/src/main/java/com/chrononote/module/account/service/AccountService.java`
- Create: `backend/src/main/java/com/chrononote/module/account/controller/AccountController.java`
- Modify: `backend/src/main/java/com/chrononote/module/account/mapper/AppAccountMapper.java` (add `@Select("SELECT * FROM app_account WHERE id = #{id} AND deleted = 0 FOR UPDATE") AppAccount selectByIdForUpdate(@Param("id") Long id);`)
- Test: `backend/src/test/java/com/chrononote/module/account/AccountAndLedgerIntegrationTest.java`

**Interfaces:**
- Consumes: `BookAuthorizationService`, `MoneyUtils`, `AppAccountMapper`, `ObjectMapper`.
- Produces:
  - `OperationLogService.record(Long bookId, Long userId, String targetType, Long targetId, String action, Object beforeObj, Object afterObj, String reason) -> void`
  - `IdempotencyService.findExisting(Long userId, String key) -> Optional<AppIdempotencyKey>` and `save(Long userId, String key, String path, int status, String responseBody) -> void`
  - `LedgerDomainService`:
    - `Map<Long, AppAccount> lockAccountsAscending(Collection<Long> accountIds)` (sorts unique IDs ascending, calls `selectByIdForUpdate`, validates found)
    - `AppAccountLedger postLedger(AppAccount lockedAccount, Long transactionId, LedgerType type, LedgerDirection direction, BigDecimal positiveAmount, String remark)` (updates `current_balance` + increments `version` + appends ledger row)
    - `void reverseTransactionLedgers(Long bookId, Long transactionId, Map<Long, AppAccount> lockedAccountsById, String remark)` (computes net `IN - OUT` per account for `transactionId`; if net != 0 appends opposite `REVERSAL` ledger)
    - `ReconcileResultVO reconcileAccount(Long bookId, Long accountId)`
  - REST endpoints:
    - `GET /api/accounts?bookId=&includeHidden=false`
    - `POST /api/accounts`
    - `PUT /api/accounts/{id}`
    - `PATCH /api/accounts/{id}/status`
    - `GET /api/accounts/{id}/ledger?pageNum=1&pageSize=20`
    - `POST /api/accounts/{id}/adjust` (header `Idempotency-Key` optional)
    - `GET /api/accounts/{id}/reconcile`

- [ ] **Step 1: Write failing integration test `AccountAndLedgerIntegrationTest.java`**

Tests to include:
- Creating account with initial balance `1000.00` creates `OPENING` `IN` ledger (`balanceBefore=0.00`, `balanceAfter=1000.00`); creating with `-200.00` creates `OPENING` `OUT` ledger (`200.00`); creating with `0.00` creates 0 ledger rows.
- `GET /api/accounts/{id}/reconcile` returns `consistent=true`, `diff="0.00"`.
- `POST /api/accounts/{id}/adjust` with `actualBalance=850.00`, `reason="盘点差异"`, `Idempotency-Key: adj-1` updates balance to `850.00`, writes 1 `ADJUSTMENT` `OUT` `150.00` ledger, writes `app_operation_log`; repeating with same `Idempotency-Key` returns same result without extra ledger row.
- `PUT /api/accounts/{id}` cannot mutate `currentBalance`.
- Cross-user `GET /api/accounts/{id}/ledger`, `POST /api/accounts/{id}/adjust`, `GET /api/accounts/{id}/reconcile` return `403`.

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -f backend/pom.xml test -Dtest=AccountAndLedgerIntegrationTest`
Expected: FAIL (classes missing).

- [ ] **Step 3: Implement `audit`, `idempotency`, `LedgerDomainService`, `AccountService`, `AccountController`**

Double check `AppAccountLedgerMapper` query:
```java
@Select("SELECT COALESCE(SUM(CASE WHEN direction = 'IN' THEN amount ELSE -amount END), 0) " +
        "FROM app_account_ledger WHERE account_id = #{accountId}")
BigDecimal sumNetBalanceByAccountId(@Param("accountId") Long accountId);

@Select("SELECT account_id AS accountId, " +
        "SUM(CASE WHEN direction = 'IN' THEN amount ELSE -amount END) AS netAmount " +
        "FROM app_account_ledger WHERE transaction_id = #{transactionId} GROUP BY account_id")
List<Map<String, Object>> sumNetByTransactionIdGroupedByAccount(@Param("transactionId") Long transactionId);
```
Notice how clean `reverseTransactionLedgers` is using `sumNetByTransactionIdGroupedByAccount`: even if a transaction is edited 5 times across 3 accounts, it always computes the exact remaining net effect per account and appends the exact opposite `REVERSAL` ledger — never double-reversing!

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -f backend/pom.xml test -Dtest=AccountAndLedgerIntegrationTest`
Expected: PASS (`BUILD SUCCESS`).

- [ ] **Step 5: Commit**

```powershell
git add backend/src/
git commit -m "feat(backend): add append-only ledger engine, audit log, idempotency, and account APIs"
```

---

## Task 5: Transaction & Transfer Engine, Reversal Edit/Delete/Reverse, Bill Query & Concurrency Tests

**Files:**
- Create: `backend/src/main/java/com/chrononote/module/transaction/entity/{AppTransaction,AppTransfer}.java`
- Create: `backend/src/main/java/com/chrononote/module/transaction/mapper/{AppTransactionMapper,AppTransferMapper}.java`
- Create: `backend/src/main/java/com/chrononote/module/transaction/dto/{TransactionCreateRequest,TransferCreateRequest,TransactionUpdateRequest,TransactionQueryRequest}.java`
- Create: `backend/src/main/java/com/chrononote/module/transaction/vo/{TransactionVO,TransactionDetailVO,OperationLogVO}.java`
- Create: `backend/src/main/java/com/chrononote/module/transaction/service/TransactionApplicationService.java`
- Create: `backend/src/main/java/com/chrononote/module/transaction/controller/TransactionController.java`
- Test: `backend/src/test/java/com/chrononote/module/transaction/TransactionAccountingIntegrationTest.java`

**Interfaces:**
- Consumes: `LedgerDomainService`, `BookAuthorizationService`, `OperationLogService`, `IdempotencyService`, `TransactionNoGenerator`, `MoneyUtils`, `AppAccountMapper`, `AppCategoryMapper`.
- Produces:
  - `GET /api/transactions` (query params: `bookId`, `startDate`, `endDate`, `type`, `categoryId`, `accountId`, `minAmount`, `maxAmount`, `keyword`, `includeReversed=false`, `pageNum=1`, `pageSize=20`; sorted `transaction_date DESC, id DESC`)
  - `GET /api/transactions/{id}` (returns `TransactionDetailVO` with `transfer` fields and `operationLogs`)
  - `POST /api/transactions` (`EXPENSE`/`INCOME`, supports `Idempotency-Key`)
  - `POST /api/transactions/transfer` (`TRANSFER`, supports `Idempotency-Key`)
  - `PUT /api/transactions/{id}` (reversal + re-post + audit; forbids switching `TRANSFER` ↔ `EXPENSE`/`INCOME`)
  - `DELETE /api/transactions/{id}` (`status=DELETED`, `deleted=1` + reversal + audit; duplicate -> `409`)
  - `POST /api/transactions/{id}/reverse` (`status=REVERSED`, `deleted=0` + reversal + audit; duplicate -> `409`)
  - Helper method `List<TransactionVO> listForExport(Long userId, TransactionQueryRequest query)` consumed by Task 6 `ExportService`.

- [ ] **Step 1: Write failing integration test `TransactionAccountingIntegrationTest.java`**

Must cover ALL MVP accounting acceptance cases from spec Section 6.1:
1. Expense: Cash `1000.00`, spend `100.00` -> Cash `900.00`, reconcile `consistent=true`.
2. Transfer: Bank `5000.00` -> Cash `500.00` -> Bank `4500.00`, Cash `1400.00`; same-account transfer -> `400`.
3. Cross-account edit: Cash expense `100.00` edited to Bank expense `200.00` -> Cash restored (`+100.00`), Bank `-200.00`, `operationLogs` has `UPDATE` snapshot, `REVERSAL` ledger present; edit again to Bank expense `150.00` -> Bank restored net `+50.00`, reconcile still `consistent=true`; switching `TRANSFER` to `EXPENSE` -> `400`.
4. Delete & Reverse: delete sets `DELETED` & restores balance; second delete -> `409`; reverse sets `REVERSED` & restores balance; second reverse -> `409`.
5. Negative balance allowed: spend `500.00` from `0.00` account succeeds with balance `-500.00`.
6. Idempotency: repeat `POST /api/transactions` and `POST /api/transactions/transfer` with same `Idempotency-Key` creates exactly 1 transaction and identical returned `transactionNo`.
7. Concurrency & Deadlock test (non-`@Transactional` test method using `ExecutorService` with 8 threads): 20 concurrent expenses + 20 concurrent bidirectional transfers (`A->B` and `B->A`) finish with zero exceptions, exact expected balances, and `reconcile.consistent == true` for both accounts.
8. Bill filters (`type`, `categoryId`, `accountId` including transfer endpoints, `minAmount`/`maxAmount`, `keyword`, date range) + stable sort `transaction_date DESC, id DESC`.
9. Cross-user IDOR returns `403` on list, detail, create, transfer, update, delete, reverse.

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -f backend/pom.xml test -Dtest=TransactionAccountingIntegrationTest`
Expected: FAIL (classes missing).

- [ ] **Step 3: Implement `TransactionApplicationService` and `TransactionController`**

Key rules:
- When filtering by `accountId` in `GET /api/transactions`, match `account_id = #{accountId} OR id IN (SELECT transaction_id FROM app_transfer WHERE from_account_id = #{accountId} OR to_account_id = #{accountId})`.
- When updating/deleting/reversing, use `@Transactional(rollbackFor = Exception.class)` and lock all old ∪ new account IDs via `ledgerDomainService.lockAccountsAscending(...)`.
- For `Idempotency-Key` handling in controller/service: validate key length `<= 128`, check `idempotencyService.findExisting` before executing; persist serialized `ApiResponse` inside same transaction.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -f backend/pom.xml test -Dtest=TransactionAccountingIntegrationTest`
Expected: PASS (`BUILD SUCCESS`).

- [ ] **Step 5: Commit**

```powershell
git add backend/src/
git commit -m "feat(backend): add transaction/transfer engine with reversal edit/delete, idempotency, and bill query"
```

---

## Task 6: Statistics Engine & CSV / Excel (.xlsx) Export

**Files:**
- Create: `backend/src/main/java/com/chrononote/module/statistics/vo/{OverviewStatsVO,CategoryStatItemVO,CategoryStatsVO,TrendPointVO,TrendStatsVO}.java`
- Create: `backend/src/main/java/com/chrononote/module/statistics/service/StatisticsService.java`
- Create: `backend/src/main/java/com/chrononote/module/statistics/controller/StatisticsController.java`
- Create: `backend/src/main/java/com/chrononote/module/export/dto/TransactionExcelRow.java`
- Create: `backend/src/main/java/com/chrononote/module/export/service/ExportService.java`
- Create: `backend/src/main/java/com/chrononote/module/export/controller/ExportController.java`
- Test: `backend/src/test/java/com/chrononote/module/statistics/StatisticsAndExportIntegrationTest.java`

**Interfaces:**
- Consumes: `BookAuthorizationService`, `AppTransactionMapper`, `AppCategoryMapper`, `TransactionApplicationService.listForExport`, `MoneyUtils`, `EasyExcel`.
- Produces:
  - `GET /api/statistics/overview?bookId=&startDate=&endDate=` -> `{ totalIncome, totalExpense, balance, savingsRate, transactionCount }` (`savingsRate` is `null` when `totalIncome == 0`)
  - `GET /api/statistics/category?bookId=&startDate=&endDate=&type=EXPENSE|INCOME` -> `{ totalAmount, items: [{ categoryId, categoryName, icon, color, amount, percentage, count }] }` (rolls level-2 up to level-1, sorted DESC by amount)
  - `GET /api/statistics/trend?bookId=&startDate=&endDate=&granularity=DAY|MONTH` -> `{ granularity, points: [{ label, income, expense, balance }] }`
  - `GET /api/export/transactions?bookId=&format=csv|xlsx&...` (CSV starts with `\uFEFF` BOM and neutralizes formula injection prefixes `=`, `+`, `-`, `@`; XLSX built with EasyExcel `TransactionExcelRow`)

- [ ] **Step 1: Write failing integration test `StatisticsAndExportIntegrationTest.java`**

Tests to include:
- With income `10000.00`, expense (level-2 早餐) `120.00`, expense (level-1 交通) `80.00`, transfer `2000.00`, deleted expense `500.00`, and adjustment `300.00`:
  - `overview` returns `totalIncome="10000.00"`, `totalExpense="200.00"`, `balance="9800.00"`, `savingsRate="98.00"`, `transactionCount=3`.
  - In a month with `0.00` income, `savingsRate` is `null`.
  - `category(EXPENSE)` rolls 早餐 into 餐饮 (`120.00`, `60.00%`) ahead of 交通 (`80.00`, `40.00%`).
  - `trend(DAY)` and `trend(MONTH)` return accurate points.
- CSV export starts with bytes `0xEF 0xBB 0xBF`, contains expected headers and rows, prefixes `=SUM(A1)` remark safely with `'=SUM(A1)`.
- XLSX export returns `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` and can be read back by `EasyExcel.read(...)` with exact row count and amounts.
- Cross-user `403` on overview, category, trend, and export.

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -f backend/pom.xml test -Dtest=StatisticsAndExportIntegrationTest`
Expected: FAIL.

- [ ] **Step 3: Implement `StatisticsService`, `StatisticsController`, `TransactionExcelRow`, `ExportService`, `ExportController`**

- Compute statistics strictly from `status = 'ACTIVE'` and `deleted = 0` rows in `app_transaction` (using `BigDecimal` aggregation in Java from indexed range query to guarantee 100% H2 + MySQL consistency and clean level-2 -> level-1 category rollup).
- CSV escaping: prepend `'` if trimmed/raw value starts with `=`, `+`, `-`, or `@`; wrap in `"` and double internal `"` when containing `,`, `"`, `\n`, `\r`.

- [ ] **Step 4: Run full backend test suite**

Run: `mvn -f backend/pom.xml test`
Expected: ALL backend tests across Tasks 1–6 PASS (`BUILD SUCCESS`).

- [ ] **Step 5: Commit**

```powershell
git add backend/src/
git commit -m "feat(backend): add statistics APIs and CSV/Excel transaction export"
```

---

## Task 7: Frontend Scaffold, Tokens, HTTP Single-Flight Refresh, Stores & Mobile Layout

**Files:**
- Create: `frontend/package.json`
- Create: `frontend/tsconfig.json`
- Create: `frontend/vite.config.ts`
- Create: `frontend/vitest.config.ts`
- Create: `frontend/index.html`
- Create: `frontend/src/main.ts`
- Create: `frontend/src/App.vue`
- Create: `frontend/src/styles/tokens.css`
- Create: `frontend/src/styles/global.css`
- Create: `frontend/src/types/{api.ts,domain.ts}`
- Create: `frontend/src/utils/{money.ts,date.ts,idempotency.ts,storage.ts}`
- Create: `frontend/src/api/{http.ts,auth.ts,book.ts,account.ts,category.ts,transaction.ts,statistics.ts,export.ts}`
- Create: `frontend/src/stores/{user.ts,book.ts,account.ts,category.ts}`
- Create: `frontend/src/router/index.ts`
- Create: `frontend/src/layouts/MobileLayout.vue`
- Test: `frontend/src/utils/__tests__/money.spec.ts`
- Test: `frontend/src/utils/__tests__/idempotency.spec.ts`

**Interfaces:**
- Produces:
  - `formatMoney(value: string | number | null | undefined, options?: { signed?: boolean; type?: TransactionType; hidden?: boolean }) -> string`
  - `createIdempotencyKey() -> string` (UUID v4 using `crypto.randomUUID()` with safe fallback)
  - `http` Axios instance (`baseURL: '/api'`, auto Bearer token, single-flight refresh on `401`, throws friendly `Error` with server `message` and `status`)
  - Typed API functions matching every endpoint in Tasks 2–6
  - Pinia stores: `useUserStore`, `useBookStore`, `useAccountStore`, `useCategoryStore`
  - `MobileLayout.vue`: 5-tab bar (`首页`, `账单`, elevated `+ 记账` center button, `统计`, `我的`).

- [ ] **Step 1: Scaffold `frontend/package.json`, configs, `tokens.css`, `global.css`, `utils/*`, and failing Vitest tests**

Install packages: `vue@^3.5.13`, `vue-router@^4.5.0`, `pinia@^2.3.1`, `vant@^4.9.18`, `axios@^1.7.9`, `echarts@^5.6.0`, `dayjs@^1.11.13`; devDeps: `vite@^6.2.0`, `@vitejs/plugin-vue@^5.2.1`, `typescript@^5.7.3`, `vue-tsc@^2.2.4`, `vitest@^3.0.7`, `@vue/test-utils@^2.4.6`, `jsdom@^26.0.0`.
Scripts: `"dev": "vite"`, `"build": "vue-tsc --noEmit && vite build"`, `"preview": "vite preview"`, `"typecheck": "vue-tsc --noEmit"`, `"test:run": "vitest run"`.
Note: import `vant/lib/index.css` globally in `main.ts` so all Vant 4 components AND `showToast`/`showConfirmDialog` styles work cleanly without needing extra auto-import plugins.

Write `frontend/src/utils/__tests__/money.spec.ts` and `idempotency.spec.ts` asserting:
- `formatMoney('1234.5') === '1,234.50'`
- `formatMoney('100.00', { signed: true, type: 'EXPENSE' }) === '-100.00'`
- `formatMoney('200.00', { signed: true, type: 'INCOME' }) === '+200.00'`
- `formatMoney('500.00', { hidden: true }) === '****'`
- `formatMoney('-25.5') === '-25.50'`
- `createIdempotencyKey()` returns distinct non-empty UUID-like strings.

- [ ] **Step 2: Install deps and run Vitest to verify tests fail before utils exist**

Run: `npm --prefix frontend install; npm --prefix frontend run test:run`
Expected: FAIL (missing `money.ts` / `idempotency.ts`).

- [ ] **Step 3: Implement tokens, global styles (430px desktop frame), types, utils, Axios client + API modules, stores, router (with placeholder lazy routes replaced in Tasks 8–11), and `MobileLayout.vue`**

Key design tokens in `tokens.css`:
- `--cn-primary: #1E4E79; --cn-primary-bright: #2563EB; --cn-gold: #D99B26; --cn-wechat: #07C160;`
- `--cn-bg: #F4F6F9; --cn-surface: #FFFFFF; --cn-border: #E5E7EB;`
- `--cn-text: #111827; --cn-text-muted: #6B7280;`
- `--cn-income: #16A34A; --cn-expense: #DC2626; --cn-transfer: #2563EB;`

- [ ] **Step 4: Run Vitest & typecheck**

Run: `npm --prefix frontend run test:run; npm --prefix frontend run typecheck`
Expected: All unit tests PASS, 0 TypeScript errors.

- [ ] **Step 5: Commit**

```powershell
git add frontend/
git commit -m "feat(frontend): scaffold Vue 3 + Vant 4 app, tokens, Axios refresh client, stores, and layout"
```

---

## Task 8: Frontend Auth Views — WeChat One-Click Login & More Methods (Phone Register / Phone Login / Account Login)

**Files:**
- Create: `frontend/src/utils/authValidators.ts`
- Create: `frontend/src/views/auth/LoginView.vue`
- Create: `frontend/src/views/auth/RegisterView.vue`
- Test: `frontend/src/views/auth/__tests__/authValidators.spec.ts`

**Interfaces:**
- Consumes: `authApi` (`getWeChatConfig`, `wechatLogin`, `sendSms`, `phoneRegister`, `phoneLogin`, `login`, `register`), `useUserStore`, `useBookStore`, Vant 4 (`showSuccessToast`, `showFailToast`, `showToast`).
- Produces: Polished `/login` and `/register` views matching spec Section 5.2.

- [ ] **Step 1: Write failing test `authValidators.spec.ts`**

Tests `isValidPhone('13800138000') === true`, `isValidPhone('12345') === false`, `isValidSmsCode('123456') === true`, `isValidSmsCode('12ab56') === false`, `isValidPassword('Pass12') === true`, `isValidPassword('123') === false`.

- [ ] **Step 2: Run test to verify it fails**

Run: `npm --prefix frontend run test:run`
Expected: FAIL (`authValidators.ts` missing).

- [ ] **Step 3: Implement `authValidators.ts`, `LoginView.vue`, and `RegisterView.vue`**

Design details:
- `LoginView.vue`:
  - Refined 「拾光记账」 header with warm gold ChronoNote emblem and concise tagline.
  - Prominent full-width `#07C160` **「微信一键登录」** primary button (`mock` mode opens a clean Vant action/dialog confirmation letting the user enter optional nickname or pick default demo profile and immediately authorize; `oauth` mode redirects to `authorizeUrl`, and handles `?code=` callback query automatically on mount).
  - Below: divider **「更多方式」** with 3 crisp pills/actions: **手机登录** (toggle tabs: `验证码登录` with 60s countdown + `devCode` helper chip in mock mode / `密码登录`), **手机注册** (navigates to `/register`), and **账号登录** (username + password).
- `RegisterView.vue`:
  - Default tab: **手机注册** (phone + 60s countdown SMS code + optional `devCode` display chip in non-prod + password + optional nickname).
  - Secondary tab: **账号注册** (username + password + nickname).
  - Bottom link returning to **微信一键登录** (`/login`).

- [ ] **Step 4: Run Vitest & typecheck**

Run: `npm --prefix frontend run test:run; npm --prefix frontend run typecheck`
Expected: All tests PASS, 0 TypeScript errors.

- [ ] **Step 5: Commit**

```powershell
git add frontend/src/
git commit -m "feat(frontend): add WeChat one-click login and phone SMS/password auth views"
```

---

## Task 9: Quick-Entry Reusable Components & Home Dashboard

**Files:**
- Create: `frontend/src/utils/amountKeypad.ts`
- Create: `frontend/src/components/PrivacyAmount.vue`
- Create: `frontend/src/components/AmountInput.vue`
- Create: `frontend/src/components/CategoryPicker.vue`
- Create: `frontend/src/components/AccountPicker.vue`
- Create: `frontend/src/components/TransactionItem.vue`
- Create: `frontend/src/views/home/HomeView.vue`
- Test: `frontend/src/utils/__tests__/amountKeypad.spec.ts`

**Interfaces:**
- Consumes: `useBookStore`, `useAccountStore`, `useCategoryStore`, `statisticsApi`, `transactionApi`, `formatMoney`, `echarts`.
- Produces:
  - Pure keypad state reducer `applyKeypadKey(current: string, key: string) -> string` (handles `0-9`, `.`, `BACKSPACE`, `CLEAR`, max 2 decimals, max 10 integer digits, no leading double zeros)
  - `PrivacyAmount` (respects `userStore.hideAmounts`)
  - `AmountInput` (mobile custom numeric keypad with `save` and `save-continue` events)
  - `CategoryPicker` (recent categories strip + 2-level icon grid)
  - `AccountPicker` (Vant popup picker showing balances & negative-balance warning badge)
  - `TransactionItem` (semantic color + `+`/`-`/`⇄` + type label badge)
  - `HomeView` (`/home`).

- [ ] **Step 1: Write failing test `amountKeypad.spec.ts`**

Tests:
- `applyKeypadKey('0', '5') === '5'`
- `applyKeypadKey('12', '.') === '12.'`
- `applyKeypadKey('12.3', '.') === '12.3'`
- `applyKeypadKey('12.34', '5') === '12.34'` (max 2 decimals)
- `applyKeypadKey('12.3', 'BACKSPACE') === '12.'`
- `applyKeypadKey('5', 'BACKSPACE') === '0'`
- `applyKeypadKey('123.45', 'CLEAR') === '0'`

- [ ] **Step 2: Run test to verify it fails**

Run: `npm --prefix frontend run test:run`
Expected: FAIL (`amountKeypad.ts` missing).

- [ ] **Step 3: Implement `amountKeypad.ts`, 5 reusable components, and `HomeView.vue`**

`HomeView.vue` sections:
1. Top header: current book selector popup, month selector (`<` / `YYYY年MM月` / `>`), privacy eye toggle (`hideAmounts`).
2. Deep-blue gradient summary card: 本月结余 (large `tabular-nums`), 收入 (`+`), 支出 (`-`), 储蓄率 (`不适用` when null).
3. Account total balance card: total balance + quick horizontal account pills (subtle warning tag if balance < 0) + link to `/account`.
4. Category overview card: ECharts donut chart + Top 4 expense categories with progress bar (tap jumps to `/bill?categoryId=...`).
5. Recent bills card: grouped by date, tap row -> `/bill/detail/:id`, quick copy button -> `/transaction/add?copyId=...`.

- [ ] **Step 4: Run Vitest & typecheck**

Run: `npm --prefix frontend run test:run; npm --prefix frontend run typecheck`
Expected: PASS, 0 TypeScript errors.

- [ ] **Step 5: Commit**

```powershell
git add frontend/src/
git commit -m "feat(frontend): add quick-entry keypad/pickers and Home dashboard"
```

---

## Task 10: Quick-Entry Transaction Form, Bill List & Bill Detail

**Files:**
- Create: `frontend/src/views/transaction/TransactionFormView.vue`
- Create: `frontend/src/views/bill/BillListView.vue`
- Create: `frontend/src/views/bill/BillDetailView.vue`

**Interfaces:**
- Consumes: `AmountInput`, `CategoryPicker`, `AccountPicker`, `TransactionItem`, `transactionApi`, `exportApi`, `createIdempotencyKey`, `useBookStore`, `useAccountStore`, `useCategoryStore`.
- Produces: `/transaction/add` (also supports `?copyId=&type=`), `/transaction/edit/:id`, `/bill`, `/bill/detail/:id`.

- [ ] **Step 1: Implement `TransactionFormView.vue`**
  - 3-way tab switch: `支出` / `收入` / `转账` (in edit mode, lock switching between `TRANSFER` and `EXPENSE`/`INCOME` with explanatory hint).
  - Pre-fills default book, last used type from `localStorage`, default account, and today's date (`Asia/Shanghai`).
  - Supports `?copyId=` to prefill amount/category/account/merchant/remark while setting date to today.
  - Submits with `Idempotency-Key` (reuses key on failed retry; rotates new key after success or clicking `再记一笔`). Disables buttons while submitting.
  - Refreshes `accountStore` and updates recent categories on success.

- [ ] **Step 2: Implement `BillListView.vue` and `BillDetailView.vue`**
  - `BillListView`: keyword search bar, filter popup (type, category, account, date range, min/max amount), export action sheet (`导出 CSV` / `导出 Excel (.xlsx)` triggering authenticated blob download), date-grouped list with Vant `List` load-more pagination.
  - `BillDetailView`: transaction number, semantic amount + type badge, category / account / transfer pair, date, merchant, remark, status pill (`ACTIVE`/`REVERSED`/`DELETED`), `操作审计记录` timeline from `operationLogs`, bottom action bar (`编辑`, `复制记账`, `删除` with Vant 4 `showConfirmDialog`).

- [ ] **Step 3: Verify typecheck & production build**

Run: `npm --prefix frontend run typecheck; npm --prefix frontend run build`
Expected: 0 TypeScript errors and Vite `dist/` builds cleanly.

- [ ] **Step 4: Commit**

```powershell
git add frontend/src/
git commit -m "feat(frontend): add quick-entry transaction form, filtered bill list, and bill detail views"
```

---

## Task 11: Statistics View (ECharts), Account / Book / Category Management & User Profile

**Files:**
- Create: `frontend/src/views/statistics/StatisticsView.vue`
- Create: `frontend/src/views/account/AccountListView.vue`
- Create: `frontend/src/views/account/AccountDetailView.vue`
- Create: `frontend/src/views/book/BookManageView.vue`
- Create: `frontend/src/views/category/CategoryManageView.vue`
- Create: `frontend/src/views/user/UserProfileView.vue`

**Interfaces:**
- Consumes: `statisticsApi`, `accountApi`, `bookApi`, `categoryApi`, `authApi`, `exportApi`, `useUserStore`, `useBookStore`, `useAccountStore`, `useCategoryStore`, `PrivacyAmount`, `echarts`.
- Produces: `/statistics`, `/account`, `/account/detail/:id`, `/book`, `/category`, `/user`.

- [ ] **Step 1: Implement `StatisticsView.vue`**
  - Period tabs: `日` / `月` / `年` / `自定义区间` with prev/next step controls.
  - Overview metrics: 总收入, 总支出, 结余, 储蓄率 (`不适用` when null).
  - ECharts category donut + ranking list (`支出` / `收入` toggle); tapping a category drills down to `/bill?categoryId=&startDate=&endDate=`.
  - ECharts income/expense/balance trend chart (`DAY` or `MONTH`). Properly disposes chart instances on unmount & resizes cleanly.

- [ ] **Step 2: Implement `AccountListView.vue` & `AccountDetailView.vue`**
  - `AccountListView`: total net balance card, negative-balance warning pill, toggle show hidden accounts, add/edit account popup (name, type, initial balance on create only, icon, color, default, hidden), enable/disable toggle.
  - `AccountDetailView`: account balance card, buttons for **余额调整** (actual balance + reason -> `POST /api/accounts/{id}/adjust` with `Idempotency-Key`) and **余额核对** (`GET /api/accounts/{id}/reconcile` showing snapshot vs ledger sum vs diff), paginated ledger timeline (`OPENING`/`EXPENSE`/`INCOME`/`TRANSFER_OUT`/`TRANSFER_IN`/`REVERSAL`/`ADJUSTMENT`).

- [ ] **Step 3: Implement `BookManageView.vue`, `CategoryManageView.vue`, and `UserProfileView.vue`**
  - `BookManageView`: list books, add/edit, set default, delete non-default books with confirm dialog.
  - `CategoryManageView`: `支出` / `收入` tabs, expandable 2-level tree, add/edit level-1 or level-2 category, sort order, enable/disable toggle (no hard delete).
  - `UserProfileView`: display avatar/nickname/username/phone, edit profile popup, change/set password popup (auto-omits `oldPassword` field when `user.hasPassword === false` for WeChat users!), quick entries to 账户管理 / 账本管理 / 分类管理 / 导出账单, logout button.

- [ ] **Step 4: Run full frontend checks**

Run: `npm --prefix frontend run test:run; npm --prefix frontend run typecheck; npm --prefix frontend run build`
Expected: All Vitest tests PASS, 0 TypeScript errors, clean production `dist/`.

- [ ] **Step 5: Commit**

```powershell
git add frontend/src/
git commit -m "feat(frontend): add statistics, account/ledger/reconcile, book, category, and profile views"
```

---

## Task 12: Deployment Templates & Full-Stack End-to-End Verification

**Files:**
- Create: `docker-compose.yml`
- Create: `.env.example`
- Create: `backend/Dockerfile`
- Create: `frontend/Dockerfile`
- Create: `frontend/nginx.conf`
- Create: `README.md`

**Interfaces:**
- Produces: Complete local & Docker deployment instructions, MySQL 8.0 + backend + frontend Nginx compose template, verified full-stack runtime.

- [ ] **Step 1: Create `docker-compose.yml`, `.env.example`, `backend/Dockerfile`, `frontend/Dockerfile`, `frontend/nginx.conf`, and `README.md`**
  - `.env.example` includes placeholders for `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `JWT_SECRET`, `WECHAT_MODE`, `WECHAT_APP_ID`, `WECHAT_APP_SECRET`, `WECHAT_REDIRECT_URI`, `SMS_MOCK_ENABLED`, `SMS_EXPOSE_DEV_CODE`.
  - `frontend/nginx.conf` serves SPA fallback (`try_files $uri $uri/ /index.html`) and proxies `/api/` to `http://backend:8080/api/`.
  - `README.md` documents local Docker-less quickstart (`local` profile + Vite dev), Docker Compose deployment (`mysql` profile), test commands, and MVP API overview.

- [ ] **Step 2: Run full backend and frontend automated verification**

Run:
```powershell
mvn -f backend/pom.xml test
npm --prefix frontend run test:run; npm --prefix frontend run typecheck; npm --prefix frontend run build
```
Expected: Backend `BUILD SUCCESS` with 0 failures/errors; Frontend Vitest PASS, 0 TS errors, clean `dist/`.

- [ ] **Step 3: Live End-to-End Smoke Verification**
  - Start backend with `mvn -f backend/pom.xml spring-boot:run -Dspring-boot.run.profiles=local` (background daemon) and wait until `http://localhost:8080/v3/api-docs` responds `200`.
  - Run a PowerShell smoke script against `http://localhost:8080` verifying:
    1. `GET /api/auth/wechat/config` returns `mode: mock`
    2. `POST /api/auth/wechat/login` creates user & bootstraps default book/4 accounts/categories
    3. `POST /api/auth/sms/send` -> `POST /api/auth/phone/register` -> `POST /api/auth/phone/login`
    4. Create expense, income, and transfer transactions; verify account balances & `reconcile` (`consistent: true`)
    5. Edit expense across accounts & verify `REVERSAL` + audit log; delete expense & verify balance restored
    6. `GET /api/statistics/overview`, `/category`, `/trend` return consistent totals
    7. `GET /api/export/transactions?format=csv` and `format=xlsx` return valid non-empty files
  - Cleanly stop the background backend process and remove temporary test H2 data (`backend/data/`) if desired (it is gitignored).

- [ ] **Step 4: Commit**

```powershell
git add docker-compose.yml .env.example backend/Dockerfile frontend/Dockerfile frontend/nginx.conf README.md
git commit -m "chore: add Docker Compose deployment templates and README"
git status
```
Ensure `shiguang-jizhang/` remains untouched and untracked.
