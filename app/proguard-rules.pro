# Ace ID release rules.
#
# The Ace ID SDK (tab.aid.sdk) is a plain Android library with no reflection in its
# public surface: models are data classes, the facade is a final class. R8's default
# optimisations are therefore safe, and keeping the rules minimal avoids pinning
# names that would otherwise be shrunk away.

# Serialization and Retrofit rules are not repeated here: the classes they protect live in
# :data, which ships them as consumer rules (data/consumer-rules.pro). Keeping them in two
# places meant the app could pass release builds while the library's own rules were stale.

# OkHttp platform hooks (from OkHttp's own consumer rules; repeated here because
# logging-interceptor is debug-only and therefore absent from release analysis).
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Never log anything about the SDK or the token store.
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
}
