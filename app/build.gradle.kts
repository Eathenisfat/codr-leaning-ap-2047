import com.android.build.api.instrumentation.*
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.commons.ClassRemapper
import org.objectweb.asm.commons.SimpleRemapper

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}

android {
    namespace = "com.codr.app"
    compileSdk = 36
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "com.codr.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 7
        versionName = "1.6"

        ndk {
            // Phones are arm64; x86_64 is for the Android emulator on a computer.
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++17", "-O2")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    signingConfigs {
        // One key kept in the repo, so an APK built anywhere installs over the last one.
        // It is public, so only install Codr APKs you got from someone you trust.
        create("codr") {
            storeFile = rootProject.file("signing/codr.keystore")
            storePassword = "codr-sideload"
            keyAlias = "codr"
            keyPassword = "codr-sideload"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("codr")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("roborazzi.test.record", "true")
                it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
                it.maxHeapSize = "3g"
                it.setForkEvery(1) // the Luau library can only be loaded once in a process
                it.maxParallelForks = 2
                // folders with libcodrluau.so and with libEGL.so.1 and libGLESv2.so.2 for this computer (see README)
                System.getenv("CODR_NATIVE")?.let { d -> it.systemProperty("java.library.path", d) }
                System.getenv("CODR_GLES")?.let { d -> it.systemProperty("codr.gles", d) }
                System.getenv("CODR_MCP_CLIENT")?.let { c -> it.environment("CODR_MCP_CLIENT", c) }
            }
        }
    }

    packaging {
        // .NET opens its native libraries by file name, so they have to be files on the phone
        jniLibs.useLegacyPackaging = true
    }

    androidResources {
        // Course JSON and the Luau runtime must be readable as plain assets.
        noCompress += listOf("json", "luau", "bin", "pck")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

chaquopy {
    defaultConfig {
        version = "3.13"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Claude (Explain button, Ask Bit, the workspace assistant)
    implementation("com.anthropic:anthropic-java:3.26.0")
    // optional public tunnel for a claude.ai connector (SSH reverse tunnel)
    // compile Java on the phone: Eclipse's compiler, and D8 to turn the result into something Android runs
    implementation("org.eclipse.jdt:ecj:3.47.0")
    implementation("com.android.tools:r8:9.6.3")
    implementation("org.ow2.asm:asm-commons:9.8")
    // .NET reaches Android's encryption through this (from Microsoft's runtime package, see tools/csharp/build.sh)
    implementation(files("libs/libSystem.Security.Cryptography.Native.Android.jar"))
    implementation("com.github.mwiede:jsch:2.28.9")
    // Godot, the build that tells about mistakes while a program runs
    implementation("org.godotengine:godot-debug:4.8.0.stable")

    testImplementation("junit:junit:4.13.2")
    // desktop ZSTD for reading .rbxl files in tests (the app uses its own native decoder)
    testImplementation("com.github.luben:zstd-jni:1.6.0-3")
    // the real org.json for plain JVM tests (Android's copy is only stubs there)
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.52.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.52.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    // OpenGL ES on a computer, to look at what the 3D view really draws
    testImplementation("org.lwjgl:lwjgl:3.3.4")
    testImplementation("org.lwjgl:lwjgl-opengles:3.3.4")
    testImplementation("org.lwjgl:lwjgl-egl:3.3.4")
    testRuntimeOnly("org.lwjgl:lwjgl:3.3.4:natives-linux")
    testRuntimeOnly("org.lwjgl:lwjgl-opengles:3.3.4:natives-linux")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

/** The Eclipse compiler uses a few parts of Java that Android 13 and older don't have. This points it to javarun/Older.java instead. */
abstract class OlderAndroid : AsmClassVisitorFactory<InstrumentationParameters.None> {
    override fun isInstrumentable(classData: ClassData) =
        classData.className in setOf("org.eclipse.jdt.internal.compiler.parser.Parser", "org.eclipse.jdt.internal.compiler.parser.Scanner")

    override fun createClassVisitor(classContext: ClassContext, nextClassVisitor: ClassVisitor): ClassVisitor =
        object : ClassVisitor(Opcodes.ASM9, ClassRemapper(nextClassVisitor, SimpleRemapper("java/lang/Runtime\$Version", "com/codr/app/javarun/Older"))) {
            override fun visitMethod(access: Int, name: String?, descriptor: String?, signature: String?, exceptions: Array<out String>?): MethodVisitor =
                object : MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, descriptor, signature, exceptions)) {
                    override fun visitMethodInsn(opcode: Int, owner: String, name: String, descriptor: String, isInterface: Boolean) {
                        if (owner == "java/lang/String" && (name == "stripIndent" || name == "translateEscapes"))
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "com/codr/app/javarun/Older", name, "(Ljava/lang/String;)Ljava/lang/String;", false)
                        else super.visitMethodInsn(opcode, owner, name, descriptor, isInterface)
                    }
                }
        }
}

androidComponents {
    onVariants { v ->
        v.instrumentation.transformClassesWith(OlderAndroid::class.java, InstrumentationScope.ALL) {}
        v.instrumentation.setAsmFramesComputationMode(FramesComputationMode.COPY_FRAMES)
    }
}
