<div align="center">
  <img src="docs/assets/logo.svg" alt="Panova Boot Logo" width="68" height="68" />
  <h1>Panova Boot</h1>
  <p>企业级中后台后端核心，内置运维控制面与业务工作空间双空间隔离（适配单企业自用与多租户 SaaS）、细粒度权限、审计日志与可插拔扩展架构。</p>
  <p><strong>简体中文</strong> | <a href="README.en.md">English</a></p>
  <p>
    <img src="https://img.shields.io/badge/Version-1.0.0--alpha.2-2563EB?style=flat" alt="Version 1.0.0-alpha.2" />
    <img src="https://img.shields.io/badge/Java-25-ED8B00?style=flat&logo=openjdk&logoColor=white" alt="Java 25" />
    <img src="https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?style=flat&logo=springboot&logoColor=white" alt="Spring Boot 4.2" />
    <img src="https://img.shields.io/badge/PostgreSQL-18%2B-4169E1?style=flat&logo=postgresql&logoColor=white" alt="PostgreSQL 18+" />
    <img src="https://img.shields.io/badge/Redis-Cache-DC382D?style=flat&logo=redis&logoColor=white" alt="Redis" />
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-PSL--1.0-0F172A?style=flat" alt="License PSL-1.0" /></a>
  </p>
  <p>
    <a href="https://panova.zclabs.dev">官网</a> ·
    <a href="https://panova.zclabs.dev/docs">在线文档</a> ·
    <a href="https://panova.zclabs.dev/plugins">插件目录</a> ·
    <a href="https://panova.zclabs.dev/pricing">授权定价</a> ·
    <a href="https://panova.zclabs.dev/docs/guide/backend-setup">快速开始</a>
  </p>
</div>

**Panova Boot** 是 **Panova** 平台的后端核心仓库，基于 Java 25、Spring Boot 4.2、MyBatis-Plus、PostgreSQL 18+ 与 Redis 构建。配套管理端前端为 `Panova Admin`，可选独立 GPL-3.0 任务调度中心见[部署任务调度中心](https://panova.zclabs.dev/docs/deploy/job-server)。

更多背景与设计说明见[项目介绍](https://panova.zclabs.dev/docs)与[功能指南](https://panova.zclabs.dev/docs/features/tenants)。

## 界面预览

### 数据概览

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/dashboard-dark.webp" />
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/dashboard-light.webp" />
  <img alt="Panova 数据概览界面预览" src="docs/assets/dashboard-light.webp" width="100%" />
</picture>

### 销售订单审批详情

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/approval-detail-dark.webp" />
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/approval-detail-light.webp" />
  <img alt="Panova 销售订单审批详情预览" src="docs/assets/approval-detail-light.webp" width="100%" />
</picture>

## 关于命名（Why Panova?）

**Panova** 由 **Pan**（承接早期开源项目 `Panis` 的初心，源自拉丁语 *pānis*，意为“日常食粮”）与 **Nova**（崭新演进）组合而成。

项目基于 **Spring Boot 4.2、Java 25 与 Vue 3** 构建，聚焦企业后台稳固高频的基础设施能力，并通过多租户隔离与可插拔插件体系按需扩展业务与技术能力。

> *Panova — Solid as daily bread, built anew for modern enterprise.*

## 项目特点

- **双工作区与多租户隔离**：`/platform` 运维控制面与 `/workspace` 业务工作空间严格分离，兼顾单企业内部自用（支持免密审计代入排障）与多租户 SaaS，按租户隔离业务数据并支持功能配额与独立角色授权。
- **细粒度权限与数据范围**：结合菜单功能权限与本人、本部门、部门及以下、指定组织等行级数据范围策略，支持多角色条件组合。
- **统一表格筛选**：后端统一解析基础筛选、高级表达式、动态排序与个人视图偏好，保证复杂列表查询一致稳定。
- **业务开发脚手架**：提供规范的 Controller / Application / Domain / Persistence 四层结构、通用查询条件工具、MapStruct 转换、统一响应 `R` / `RPage` 与国际化异常 `BizException`。
- **全链路审计与日志中心**：记录操作日志、字段级变更前后对比、登录日志、接口访问与异常明细，通过 `traceId` 串联排查。
- **单数据源分模块迁移与可插拔插件**：采用 Flyway 管理核心表与各可选模块独立历史表；日志存储、IP 归属地、文件存储、消息渠道、扫码登录、审批引擎及 `job-bridge` 均作为独立插件按需装配。

## 快速运行

请先准备 **JDK 25**、**PostgreSQL 18+** 与 **Redis**，参考[启动后端指南](https://panova.zclabs.dev/docs/guide/backend-setup)创建开发数据库并配置 `.env/.env.local`，然后在仓库根目录执行：

```bash
./gradlew :panova-boot-bootstrap:bootRun
```

默认服务端口为 `http://localhost:8080`，本地 OpenAPI 文档地址为 `http://localhost:8080/swagger-ui.html`。首次启动会自动运行 Flyway 数据库迁移，请务必使用专用开发数据库。

## 项目结构

```text
panova-boot/
├── panova-boot-bootstrap/      # 应用启动入口、装配配置、核心 Flyway 迁移与全局测试
├── panova-boot-modules/        # 核心模块（system、log）与可选业务模块（基础版带 sales）
├── panova-boot-common/         # 共享常量、基础类型与纯算法工具（无 Spring / IO 依赖）
├── panova-boot-infrastructure/ # Web、认证、数据权限、缓存、事务与 i18n 等公共基础设施
├── panova-boot-plugins/        # 内置插件与契约（存储、消息、日志、IP、任务桥接及登录契约；审批引擎和更多实现可另外接入）
├── gradle/                     # Gradle Wrapper、版本目录（libs.versions.toml）与 Checkstyle 配置
└── docs/                       # 本地 Compose 配置与预览资源
```

各模块职责与一次请求的完整调用链路见[项目结构文档](https://panova.zclabs.dev/docs/develop/structure)，新增业务接口指南见[后端模块开发](https://panova.zclabs.dev/docs/develop/backend/business-module)。

## 技术栈

Java 25、Spring Boot 4.2、MyBatis-Plus、PostgreSQL 18+、Redis、Sa-Token、Flyway、MapStruct 与 Gradle Kotlin DSL。统一依赖版本声明见 [gradle/libs.versions.toml](gradle/libs.versions.toml)，构建使用仓库内置的 [Gradle Wrapper](gradle/wrapper/gradle-wrapper.properties)。

## 开发与部署

完整配置与运维手册均发布在 Panova 在线文档：

- [后端配置](https://panova.zclabs.dev/docs/config/backend)：环境变量、PostgreSQL 连接、Redis 缓存与启动参数。
- [任务调度配置](https://panova.zclabs.dev/docs/config/jobs)：独立调度服务 `panova-job-server`、内置无 GPL 执行器与首次任务校验。
- [部署运维指南](https://panova.zclabs.dev/docs/deploy)：JAR 打包、Docker、systemd、Nginx 反向代理与升级备份流程。
- [常见问题](https://panova.zclabs.dev/docs/faq)：启动报错、数据权限、审计日志与生产排查指南。

## 参与贡献

提交前按[仓库约定](AGENTS.md)验证受影响的行为，运行 `./gradlew check :panova-boot-bootstrap:archTest` 完成[全量检查](AGENTS.md#检查)。表结构变更遵循仓库的 Flyway 迁移约定，接口或配置变更同步更新官网文档。

## 许可证

本仓库核心源码遵循 [Panova Source License 1.0 (PSL-1.0)](LICENSE)：

- **个人学习与内部非生产评估免费**：个人开发者可在本地用于非商业学习与技术研究，企业或团队可在内部非生产环境中用于技术选型与评估，使用须保留原有版权与许可声明。
- **商业使用与商业功能插件须事先授权**：商业项目、生产环境部署、客户交付、对外提供 SaaS/商业服务，以及工作流引擎、开放平台、S3 存储、商业消息通道与扫码登录等商业插件均须事先取得授权（授权联系：`license@zclabs.cn`）。
- **关联组件许可隔离**：可选的独立任务调度服务 `panova-job-server` 采用 GPL-3.0 协议并运行在独立进程中；`panova-boot` 严禁引入 `com.xxl..` 或 GPL-3.0 传递依赖，关闭 `job-bridge` 即可完全不部署调度中心。第三方组件适用各自的开源协议。

完整授权条款见仓库根目录 [LICENSE](LICENSE) 与[使用许可说明](https://panova.zclabs.dev/docs/license)。
