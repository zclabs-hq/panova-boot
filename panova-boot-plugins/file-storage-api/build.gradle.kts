// file-storage-api：文件存储接口与各实现共用的对象键工具，项目内只依赖 common
plugins {
    `java-library`
}

dependencies {
    implementation(project(":panova-boot-common"))
}
