plugins {
    alias(libs.plugins.messenger.android.library)
    alias(libs.plugins.messenger.android.compose)
    alias(libs.plugins.messenger.hilt)
    alias(libs.plugins.messenger.product.flavors)
}

android {
    namespace = "com.iamasaw.privacy.feature.chat"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:domain"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:navigation"))
    implementation(project(":core:ui"))
    implementation(project(":core:notifications"))

    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)
    implementation(libs.androidx.hilt.viewmodel.compose)
    implementation(libs.androidx.paging.compose)

    testImplementation(project(":core:testing"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
