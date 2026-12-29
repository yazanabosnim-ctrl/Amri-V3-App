-keep class com.amri.app.** { *; }
-keep class android.speech.** { *; }
-keep class org.vosk.** { *; }
-keepclassmembers class * implements android.speech.RecognitionListener {
    public *;
}
