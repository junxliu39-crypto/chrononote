# 拾光记账（ChronoNote）MVP

轻量、账务准确、可扩展的个人记账全栈应用（移动端优先 H5 + 模块化单体 Spring Boot 3.4 后端）。

## 核心能力（Stage 1 MVP）

- **多样认证**：微信一键登录（生产标准 OAuth2 / 本地 Mock 一键体验）、更多方式（手机验证码注册、手机验证码/密码登录、账号密码登录）、JWT + Refresh Token 轮换刷新、无密码微信用户首次直接设置密码
- **个人多账本与分类**：自动初始化默认账本「我的账本」、4 个默认账户（现金/微信/支付宝/银行卡）及 16 大收支一二级分类树；历史分类仅停用不物理删除
- **不可变流水账务核心**：所有余额变更经 `LedgerDomainService` 升序行锁 (`SELECT ... FOR UPDATE`) 写入只追加 `app_account_ledger`；编辑/删除/撤销均采用反向 `REVERSAL` 冲正流水 + 操作审计快照；支持余额调整 (`ADJUSTMENT`) 与一键重算核对
- **幂等防重与防越权**：写接口支持 `Idempotency-Key` 持久化防重；全部账本/账户/分类/交易/统计/导出接口强制校验成员归属（越权返回 `403`）
- **统计与导出**：期间总览与储蓄率、分类占比排行（二级自动汇总至一级）、日/月收支趋势图（ECharts）、按筛选条件导出 CSV（UTF-8 BOM + 公式注入防护）与 Excel (`.xlsx`)

## 本机快速启动（免 Docker）

### 1. 启动后端（`local` Profile，H2 MySQL 兼容模式文件库）
```powershell
mvn -f backend/pom.xml spring-boot:run "-Dspring-boot.run.profiles=local"
```
接口文档：`http://localhost:8080/swagger-ui.html`

### 2. 启动前端（Vue 3 + TypeScript + Vant 4 + Vite）
```powershell
Push-Location frontend
npm install
npm run dev
```
访问：`http://localhost:5173`（宽屏自动居中呈现 430px 移动画布）

## 自动化测试

```powershell
# 后端全量单元测试 & MockMvc 集成测试（含并发防死锁与 IDOR 越权）
mvn -f backend/pom.xml test

# 前端单元测试、TypeScript 严格类型检查与生产构建
Push-Location frontend
npm run test:run
npm run typecheck
npm run build
```

## Docker Compose 部署（MySQL 8.0 + 后端 + Nginx）

```powershell
Copy-Item .env.example .env
# 编辑 .env 填入真实 DB_PASSWORD、JWT_SECRET、微信 OAuth 参数
docker compose up -d --build
```
