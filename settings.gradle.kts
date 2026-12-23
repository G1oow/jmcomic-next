pluginManagement {
    repositories {
        maven("https://maven.aliyun.com/repository/public")
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        maven("https://maven.aliyun.com/repository/central")
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // 阿里云镜像缺少 jmcomic-api / jmcomic-android-support 的 v2.0.0 JAR，
        // 只命中 POM 后不会继续回退，这里让镜像直接排除该组，由 Maven Central 解析。
        // 不使用 exclusiveContent，避免 CI 清空仓库后规则残留导致无法解析。
        maven("https://maven.aliyun.com/repository/public") {
            content { excludeGroup("io.github.jukomu") }
        }
        maven("https://maven.aliyun.com/repository/google") {
            content { excludeGroup("io.github.jukomu") }
        }
        maven("https://maven.aliyun.com/repository/gradle-plugin") {
            content { excludeGroup("io.github.jukomu") }
        }
        maven("https://maven.aliyun.com/repository/central") {
            content { excludeGroup("io.github.jukomu") }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "jm-mobile-android6"
include(":app")

