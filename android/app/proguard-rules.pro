# The WebView bridge calls these by name from JavaScript.
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
# Lives in android.print to reach the framework's package-private print callbacks.
-keep class android.print.PdfPrinter { *; }
-keep class android.print.PdfPrinter$* { *; }
-dontwarn android.print.**

# Razorpay Checkout (its documented rules)
-keepattributes JavascriptInterface
-keepattributes *Annotation*
-dontwarn com.razorpay.**
-keep class com.razorpay.** {*;}
-optimizations !method/inlining/*
-keepclasseswithmembers class * {
  public void onPayment*(...);
}
