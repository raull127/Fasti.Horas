# Mantener metadatos necesarios para kotlinx.serialization y Navigation Compose
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preservar cualquier modelo @Serializable de la app, rutas, exportación y API Cloudflare
-keep @kotlinx.serialization.Serializable class com.graficasbk.app.** { *; }
-keep,includedescriptorclasses class com.graficasbk.app.ui.navigation.AppRoute** { *; }
-keep,includedescriptorclasses class com.graficasbk.app.data.export.** { *; }
-keep,includedescriptorclasses class com.graficasbk.app.data.remote.** { *; }

# ML Kit (Document Scanner 16.0.0-beta1 + Text Recognition offline 16.0.1 + componentes internos)
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-keep class com.google.android.datatransport.** { *; }
-keep class com.google.firebase.components.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.internal.mlkit_**

# Dependencias opcionales de JVM que OkHttp/Okio mencionan pero no existen en Android
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**