plugins {
    alias(libs.plugins.messenger.android.application)
    alias(libs.plugins.messenger.android.compose)
    alias(libs.plugins.messenger.hilt)
    alias(libs.plugins.messenger.product.flavors)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.iamasaw.privacy"

    defaultConfig {
        applicationId = "com.iamasaw.privacy"
        versionCode = 1
        versionName = "1.0"
    }

    productFlavors {
        named("local") {
            applicationIdSuffix = ".local"
        }
        named("dev") {
            applicationIdSuffix = ".dev"
        }
        named("demo") {
            applicationIdSuffix = ".demo"
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:testing"))
    implementation(project(":core:navigation"))
    implementation(project(":core:database"))
    implementation(project(":core:notifications"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:contacts"))
    implementation(project(":feature:chatlist"))
    implementation(project(":feature:chat"))
    implementation(project(":feature:settings"))
    implementation(project(":sync"))

    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
}
