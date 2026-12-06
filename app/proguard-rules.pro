# yt-dlp wrapper: JSON mapping + reflection-loaded ffmpeg module
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.compress.**
# The extractor unpacks its runtime with commons-compress, which instantiates its
# zip extra-field classes by reflection. Stripped, the release build crashes on first use.
-keep class org.apache.commons.compress.archivers.zip.** { *; }
-dontwarn java.beans.**
