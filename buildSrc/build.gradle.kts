plugins {
    `kotlin-dsl`
}

repositories {
    mavenCentral()
}

gradlePlugin {
    plugins {
        register("verify-no-direct-hutool") {
            id = "verify-no-direct-hutool"
            implementationClass = "VerifyNoDirectHutoolPlugin"
        }
        register("verify-module-conventions") {
            id = "verify-module-conventions"
            implementationClass = "VerifyModuleConventionsPlugin"
        }
    }
}
