plugins {
    alias(libs.plugins.messenger.android.library)
    alias(libs.plugins.messenger.hilt)
    alias(libs.plugins.messenger.product.flavors)
}

android {
    namespace = "com.iamasaw.privacy.core.domain"
}

dependencies {
    api(project(":core:data"))
    implementation(libs.javax.inject)
}
