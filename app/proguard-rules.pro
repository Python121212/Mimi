# Keep JNI entry points and the vendored llama.cpp Android wrapper intact.
-keep class com.arm.aichat.** { *; }
-keepclassmembers class com.arm.aichat.internal.InferenceEngineImpl { native <methods>; }
