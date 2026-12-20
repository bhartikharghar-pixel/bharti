-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
# Website pages ka bridge (window.AndroidInterface) aur printer code ko chhota na karo
-keepclassmembers class com.bharti.pro.web.WebPageActivity$WebBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class android.print.** { *; }
-keep class com.bharti.pro.web.** { *; }
-dontwarn android.print.**
# Native Bill print page ka JS bridge (anonymous class) - methods ke naam na badlein
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
