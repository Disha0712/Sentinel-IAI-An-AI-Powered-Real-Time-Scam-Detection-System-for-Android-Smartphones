// ── app/build.gradle (Groovy) or app/build.gradle.kts ──────────────────────
// Add these inside dependencies {}

// TensorFlow Lite
implementation("org.tensorflow:tensorflow-lite:2.14.0")
implementation("org.tensorflow:tensorflow-lite-support:0.4.4")

// Room
val roomVersion = "2.6.1"
implementation("androidx.room:room-runtime:$roomVersion")
implementation("androidx.room:room-ktx:$roomVersion")
kapt("androidx.room:room-compiler:$roomVersion")

// Coroutines
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

// Firebase Auth (already present — ensure BOM is included)
implementation(platform("com.google.firebase:firebase-bom:32.7.0"))
implementation("com.google.firebase:firebase-auth-ktx")

// ── Enable kapt plugin if not already present ───────────────────────────────
// In plugins {} block:
//   id("kotlin-kapt")
