# Keep NewPipeExtractor and its JS engine (reflection is used internally).
-keep class org.mozilla.** { *; }
-keep class org.schabi.newpipe.** { *; }
-dontwarn org.mozilla.**
-dontwarn javax.annotation.**
-dontwarn com.google.protobuf.**
