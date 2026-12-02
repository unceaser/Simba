# jsoup має необов'язкову залежність від re2j — вона нам не потрібна
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.annotations.**

# ---- Розширення манги (Mihon/Tachiyomi) ----
# Розширення завантажуються під час роботи й звертаються до класів застосунку за іменами,
# тому імена не скорочуємо (так само робить Mihon), а публічне API бібліотек зберігаємо.
-dontobfuscate
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod

-keep class eu.kanade.tachiyomi.** { public protected *; }
-keep,allowshrinking class * extends uy.kohesive.injekt.api.FullTypeReference

-keep,allowoptimization class androidx.preference.** { public protected *; }
-keep,allowoptimization class kotlin.** { public protected *; }
-keep,allowoptimization class kotlinx.coroutines.** { public protected *; }
-keep,allowoptimization class kotlinx.serialization.** { public protected *; }
-keep,allowoptimization class okhttp3.** { public protected *; }
-keep,allowoptimization class okio.** { public protected *; }
-keep,allowoptimization class org.jsoup.** { public protected *; }
-keep,allowoptimization class rx.** { public protected *; }
-keep,allowoptimization class app.cash.quickjs.** { public protected *; }
-keep,allowoptimization class uy.kohesive.injekt.** { public protected *; }
-keep,allowoptimization class com.squareup.zstd.** { public protected *; }

-keepclassmembers class * implements java.io.Serializable {
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# RxJava 1.x
-dontwarn sun.misc.**
-keepclassmembers class rx.internal.util.unsafe.*ArrayQueue*Field* {
   long producerIndex;
   long consumerIndex;
}
-keepclassmembers class rx.internal.util.unsafe.BaseLinkedQueueProducerNodeRef {
    rx.internal.util.atomic.LinkedQueueNode producerNode;
}
-keepclassmembers class rx.internal.util.unsafe.BaseLinkedQueueConsumerNodeRef {
    rx.internal.util.atomic.LinkedQueueNode consumerNode;
}
-dontnote rx.internal.util.PlatformDependent

# okhttp
-keepclasseswithmembers class okhttp3.MultipartBody$Builder { *; }
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# kotlinx.serialization
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep class kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.** { <methods>; }
-keepclassmembers class com.pylypchuk.simba.** { *** Companion; }
-keepclasseswithmembers class com.pylypchuk.simba.** { kotlinx.serialization.KSerializer serializer(...); }
