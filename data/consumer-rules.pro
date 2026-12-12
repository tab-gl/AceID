# Consumer rules for the :data module.
#
# The kotlinx.serialization rules that used to live only in app/proguard-rules.pro are
# reproduced here because `tab.aid.data.api.*` is where the DTOs are declared. R8 sees
# this file whenever :data is minified, including when the app module is not — and a
# library that relies on its consumer's rules is one refactor away from a stripped
# serializer that only fails in release.

# kotlinx.serialization: generated serializers are resolved reflectively by the
# `serializer()` companion function, so both the companion and the generated class must
# survive.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class tab.aid.data.api.**$$serializer { *; }
-keepclassmembers class tab.aid.data.api.** {
    *** Companion;
}
-keepclasseswithmembers class tab.aid.data.api.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit builds a proxy from the interface and reads its generic signatures, so the
# service interface and the generic type information must be kept. Retrofit ships its own
# consumer rules for its internals; this covers the interface declared in this module.
-keep,allowobfuscation,allowshrinking interface tab.aid.data.api.AceIdApi
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keepattributes Signature, Exceptions
