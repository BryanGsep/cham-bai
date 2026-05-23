# Add project-specific ProGuard rules here.

# Keep OpenCV classes (loaded via JNI)
-keep class org.opencv.** { *; }

# Keep Compose runtime
-keep class androidx.compose.runtime.** { *; }
