// 基础设施层：持久化、缓存、安全等跨业务技术能力
plugins {
    `java-library`
}

dependencies {
    // 业务模块共用的技术依赖，通过 api 导出，依赖 infrastructure 的模块不再重复声明：
    // 1. 公开 API 里出现的类型：R / BizException 等公共类型、Repository 基类与查询条件中的 MyBatis-Plus 类型、
    //    数据权限拦截器中的 jsqlparser 类型、Web 工具类中的 Servlet 类型
    // 2. 每个业务模块都要用的技术栈：Controller 鉴权注解（Sa-Token）、接口文档注解（swagger）、对象映射（MapStruct）
    // 3. 归属基础设施的通用能力：本地缓存（Caffeine）
    api(project(":panova-boot-common"))
    api(libs.spring.boot.starter.webmvc)
    api(libs.mybatis.plus.spring.boot4.starter)
    api(libs.mybatis.plus.jsqlparser)
    api(libs.sa.token.spring.boot4.starter)
    api(libs.swagger.annotations.jakarta)
    api(libs.mapstruct)
    api(libs.caffeine)

    // 插件契约，由 infrastructure 内部调用
    implementation(project(":panova-boot-plugins:log-storage-api"))
    implementation(project(":panova-boot-plugins:ip-region-api"))

    // 只在 infrastructure 内部使用的技术实现
    implementation(libs.springdoc.openapi.starter.webmvc.ui)
    implementation(libs.spring.security.crypto)
    implementation(libs.spring.boot.starter.restclient)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.data.redis)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.aspectj)
    implementation(libs.commons.pool2)
    implementation(libs.sa.token.jwt)
    implementation(libs.sa.token.redis.template)

    // Flyway 迁移（BOM）
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.flyway.database.postgresql)

    // 登录验证码：ALTCHA 运行时需要 org.json，tianai 只用核心包
    implementation(libs.altcha)
    runtimeOnly(libs.org.json)
    implementation(libs.tianai.captcha)

    annotationProcessor(libs.spring.boot.configuration.processor)
}
