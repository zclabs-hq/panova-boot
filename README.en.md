<div align="center">
  <img src="docs/assets/logo.svg" alt="Panova Boot Logo" width="68" height="68" />
  <h1>Panova Boot</h1>
  <p>Enterprise backend core with dual-workspace isolation for both single-company systems and multi-tenant SaaS, built on Java 25, Spring Boot 4.2, PostgreSQL 18+, and Redis.</p>
  <p><a href="README.md">简体中文</a> | <strong>English</strong></p>
  <p>
    <img src="https://img.shields.io/badge/Version-1.0.0--alpha.1-2563EB?style=flat" alt="Version 1.0.0-alpha.1" />
    <img src="https://img.shields.io/badge/Java-25-ED8B00?style=flat&logo=openjdk&logoColor=white" alt="Java 25" />
    <img src="https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?style=flat&logo=springboot&logoColor=white" alt="Spring Boot 4.2" />
    <img src="https://img.shields.io/badge/PostgreSQL-18%2B-4169E1?style=flat&logo=postgresql&logoColor=white" alt="PostgreSQL 18+" />
    <img src="https://img.shields.io/badge/Redis-Cache-DC382D?style=flat&logo=redis&logoColor=white" alt="Redis" />
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-PSL--1.0-0F172A?style=flat" alt="License PSL-1.0" /></a>
  </p>
  <p>
    <a href="https://panova.zclabs.dev">Website</a> ·
    <a href="https://panova.zclabs.dev/docs">Documentation</a> ·
    <a href="https://panova.zclabs.dev/plugins">Plugins</a> ·
    <a href="https://panova.zclabs.dev/pricing">Pricing</a> ·
    <a href="https://panova.zclabs.dev/docs/guide/backend-setup">Quick Start</a>
  </p>
</div>

**Panova Boot** is the backend core repository of the **Panova** platform, providing tenant isolation, fine-grained permissions, audit logging, and a pluggable architecture built on Java 25, Spring Boot 4.2, MyBatis-Plus, PostgreSQL 18+, and Redis. The companion frontend is **Panova Admin**, and the optional standalone GPL-3.0 scheduler is documented in [Job Server Deployment](https://panova.zclabs.dev/docs/deploy/job-server).

For architecture background and built-in capabilities, visit the [Project Introduction](https://panova.zclabs.dev/docs) and [Features Guide](https://panova.zclabs.dev/docs/features/tenants).

## Screenshots

### Dashboard Overview

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/dashboard-dark.webp" />
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/dashboard-light.webp" />
  <img alt="Panova Dashboard Overview" src="docs/assets/dashboard-light.webp" width="100%" />
</picture>

### Sales Order Approval Detail

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/approval-detail-dark.webp" />
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/approval-detail-light.webp" />
  <img alt="Panova Sales Order Approval Detail" src="docs/assets/approval-detail-light.webp" width="100%" />
</picture>

## Why Panova?

**Panova** combines **Pan** (carrying forward the spirit of our earlier open-source project `Panis`, from the Latin *pānis*, meaning "daily bread") with **Nova** (meaning renewed evolution).

Built on **Spring Boot 4.2, Java 25, and Vue 3**, Panova delivers dependable day-to-day enterprise backend primitives while scaling cleanly through multi-tenant isolation and pluggable modules.

> *Panova — Solid as daily bread, built anew for modern enterprise.*

## Key Features

- **Dual Workspaces & Multi-Tenancy**: Strict separation between the `/platform` operations console (with passwordless audited impersonation) and `/workspace` business spaces for both single-company systems and multi-tenant SaaS, with tenant data isolation, quotas, and independent role authorization.
- **Role & Row-Level Data Permissions**: Combines menu/action permissions with self, department, subtree, organization, and custom row-level data scopes across role rules.
- **Unified Table Querying**: Parses standard filters, advanced filter expressions, dynamic sorting, and personal view preferences consistently on the backend.
- **Modular Development Scaffolding**: Clean Controller / Application / Domain / Persistence layering, reusable query/update builders, MapStruct assemblers, unified `R` / `RPage` responses, and i18n-backed `BizException`.
- **End-to-End Audit & Log Center**: Captures operation logs, field-level change tracking, login trails, API access records, and exceptions correlated via `traceId`.
- **Per-Module Flyway Migrations & Plugins**: Single-datasource schema evolution with isolated module history tables; file storage, messaging channels, OAuth QR login, workflow engine, log storage, IP region lookup, and `job-bridge` are all pluggable.

## Quick Start

Install **JDK 25**, **PostgreSQL 18+**, and **Redis**, prepare a dedicated development database and `.env/.env.local` by following the [Backend Setup Guide](https://panova.zclabs.dev/docs/guide/backend-setup), and run from the repository root:

```bash
./gradlew :panova-boot-bootstrap:bootRun
```

The server listens on `http://localhost:8080` by default, with local OpenAPI docs available at `http://localhost:8080/swagger-ui.html`. Initial startup runs Flyway database migrations automatically—always point to a dedicated development database.

## Project Structure

```text
panova-boot/
├── panova-boot-bootstrap/      # Application entrypoint, assembly config, core Flyway migrations, and global tests
├── panova-boot-modules/        # Core modules (system, log) and optional business modules (includes sales in the base edition)
├── panova-boot-common/         # Shared constants, base types, and pure utilities (no Spring / IO dependencies)
├── panova-boot-infrastructure/ # Web, auth, data scope, caching, transactions, and i18n infrastructure
├── panova-boot-plugins/        # Built-in adapters and contracts (storage, messaging, log, IP region, job bridge, OAuth contract; workflow engine and other adapters can be added separately)
├── gradle/                     # Gradle Wrapper, version catalog (libs.versions.toml), and Checkstyle config
└── docs/                       # Local Compose configuration and preview assets
```

See [Project Structure](https://panova.zclabs.dev/docs/develop/structure) for request flow across layers and [Backend Module Development](https://panova.zclabs.dev/docs/develop/backend/business-module) for adding new modules.

## Tech Stack

Java 25, Spring Boot 4.2, MyBatis-Plus, PostgreSQL 18+, Redis, Sa-Token, Flyway, MapStruct, and Gradle Kotlin DSL. Dependency versions are centralized in [gradle/libs.versions.toml](gradle/libs.versions.toml), built with the bundled [Gradle Wrapper](gradle/wrapper/gradle-wrapper.properties).

## Configuration & Deployment

Complete operational guides are published in the online documentation:

- [Backend Configuration](https://panova.zclabs.dev/docs/config/backend): Environment variables, PostgreSQL, Redis, and runtime flags.
- [Job Scheduling](https://panova.zclabs.dev/docs/config/jobs): Standalone `panova-job-server`, built-in GPL-free executor, and initial task verification.
- [Deployment Guide](https://panova.zclabs.dev/docs/deploy): Executable JARs, Docker, systemd, Nginx reverse proxy, upgrades, and backups.
- [FAQ](https://panova.zclabs.dev/docs/faq): Startup troubleshooting, data scope, audit logging, and production operations.

## Contributing

Follow the [repository checks](AGENTS.md#检查) and run `./gradlew check :panova-boot-bootstrap:archTest` before submitting changes. Verify schema changes using the Flyway policy in [AGENTS.md](AGENTS.md). Update the documentation site when APIs or configuration change.

## License

The core source code in this repository is governed by the [Panova Source License 1.0 (PSL-1.0)](LICENSE):

- **Free for personal learning and internal non-production evaluation**: Individuals may use it locally for non-commercial study and technical research, and teams may evaluate it in internal non-production environments while retaining all copyright and license notices.
- **Commercial use and commercial plugins require prior authorization**: Production deployment, commercial projects, client delivery, hosted services, and commercial plugins (workflow engine, Open Platform, S3 storage, commercial SMS channels, OAuth QR login, etc.) require a valid license (`license@zclabs.cn`).
- **License isolation with external components**: The optional `panova-job-server` scheduler is licensed under GPL-3.0 and runs as a separate process; `panova-boot` strictly prohibits `com.xxl..` or GPL-3.0 dependencies and can run without deploying the scheduler when `job-bridge` is disabled. Third-party dependencies remain under their respective licenses.

Read [LICENSE](LICENSE) and the [Licensing Documentation](https://panova.zclabs.dev/docs/license) for full terms.
