# panova-boot

管理系统后端。Java 25、Spring Boot 4.2、MyBatis-Plus、PostgreSQL 18+、Redis、Sa-Token、Flyway、MapStruct。

改前用 `git status`、`git diff`、`git diff --cached` 核对并保留已有改动。`spotlessApply` 仅用于本次改动模块。提交时用简体中文 `type(scope): 描述`。

## 实现约定

1. 业务模块参考 `sales-api` / `sales-core`。仅 `system`、`log` 为核心，其余可插拔。`*-core` 互不依赖，跨模块经 `*-api` 和 SPI / Registry，可选 `SysApprovalApi` 用 `ObjectProvider`。禁止依赖 `com.xxl..`。
2. 1.0 正式发布前直接改 `V1.0.0_1` / `V1.0.0_2`，用新建空库验证。发布后只加增量迁移，不改已执行的 `V*.sql`。菜单、内置套餐、编号规则等系统数据只写 Flyway 种子，可选模块放 `src/main/resources/db/module-migration/<module>/`。用 `WHERE NOT EXISTS` 保证幂等，主键按 `V1.0.0_2__seed_data.sql` 文件头分配雪花号段。
3. 每张表对应一个带模块前缀的 Application Service，不建纯转发层。同模块只读走 Repository，校验和写入走 Service。能用 SQL 筛选的条件放在 `RepositoryImpl`。
4. 编辑、删除和状态流转禁止使用 `SELECT FOR UPDATE`。在 `DataScopeContextHolder.callWithWriteRules(...)` 内按 WRITE 范围查询后，用 `VersionChecks` 校验必传的非负整数 `version`（`0` 合法）并执行条件更新；冲突统一返回 `ResultCode.CONCURRENT_UPDATE`（`40008`）。完整实体用 `update(entity)` 触发审计和 `@Version`；仅当所有实体更新都传全字段时用 `FieldStrategy.ALWAYS`。不读实体的条件更新用 `UpdateConditions`，限制来源状态并执行 `version = version + 1`。跨记录或无共同主行的不变量，在最外层局部声明 `@Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)`。
5. 异步切线程前提取快照，系统任务用 `BackgroundIdentity.runAsPlatform` / `runInWorkspace`。`AfterCommitAction` 回调不读写库，需入库时另开 `REQUIRES_NEW` 事务并设 `rollbackFor = Exception.class`。Redis 键用 `panova:{module}:{purpose}[:{id}]`，PII 先哈希。在 `RedisScripts` 注明 Lua 的 `KEYS`、`ARGV` 和返回顺序。
6. `*-api` DTO 仅直接暴露给 HTTP 接口时加 `@Schema`。用户提示走 `BizException.i18n(...)`，说明如何处理，不暴露 SQL 或 token。接口或配置变更核对 `panova-site`。
7. **依赖字段书写**：常量（`static final`）、数据或状态字段及 `@Value` 配置字段保留 Javadoc；Spring 组件经 `@RequiredArgsConstructor` / `@AllArgsConstructor` 构造器注入的 `private final` 依赖字段不写 Javadoc，按职责分类（如 Registry / Recorder / Repository / Assembler / Service / Api 与 `ObjectProvider` / Guard / 基础设施与框架组件）归组，同类紧邻，不同类之间空一行，参考 `SysMessageService`。

## 检查

模块装配测试随模块放在 `src/assemblyTest/java`，由 bootstrap 统一执行。全局测试放在 `panova-boot-bootstrap/src/test/java`。按改动验证正常路径和相关风险，例如越权被拒、旧版本不覆盖新数据。迁移实测与构建结果分开记录。

```bash
./gradlew :panova-boot-bootstrap:test --tests '*SalesOrderServiceTest'  # 按需换成相关测试
./gradlew check :panova-boot-bootstrap:archTest  # 全量验证，check 不含 archTest
./gradlew compileJava                            # 仅编译
./gradlew :panova-boot-bootstrap:bootRun         # 本地启动，读取 .env/.env.local
```
