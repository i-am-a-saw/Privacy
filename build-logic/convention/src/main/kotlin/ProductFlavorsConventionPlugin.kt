import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.invoke

class ProductFlavorsConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        extensions.configure<CommonExtension> {
            flavorDimensions += "environment"

            productFlavors {
                create("local") { dimension = "environment" }
                create("dev") { dimension = "environment" }
                create("demo") { dimension = "environment" }
            }
        }
    }
}
