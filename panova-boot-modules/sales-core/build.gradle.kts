// sales-core：销售模块实现；调用系统模块功能时只依赖 system-api
plugins {
    `java-library`
}

dependencies {
    implementation(project(":panova-boot-infrastructure"))
    implementation(project(":panova-boot-modules:sales-api"))
    implementation(project(":panova-boot-modules:system-api"))
    // 导入行类型用 @ExcelProperty 声明列名，由系统模块按模板读取
    implementation(libs.fesod.sheet)
}
