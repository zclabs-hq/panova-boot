// 公共技术层：统一响应、异常、常量与工具，依赖保持稳定
plugins {
    `java-library`
}

dependencies {
    // 稳定 API 和 JSON 工具实现，不在纯基础层注册 Spring Bean
    api(libs.jackson.annotations)
    api(libs.jakarta.validation.api)
    implementation(libs.jackson.databind)
    implementation(libs.slf4j.api)

    // 向下游传递的工具依赖
    api(libs.guava)
    api(libs.commons.lang3)

    // 公共类型携带的注解需在下游编译时可见，运行时由应用装配
    compileOnlyApi(libs.swagger.annotations.jakarta)
    compileOnlyApi(libs.jetbrains.annotations)
}
