# JellyWrist R8 rules (PLAN.md §8, task 14).
#
# Principle: keep only what R8 cannot prove reachable. Hilt/Dagger, Room
# (*_Impl classes) and Media3 ship their own consumer rules in their AARs —
# do NOT duplicate them here, they would have to be maintained twice.

# ── Jellyfin SDK: generated @Serializable DTOs ───────────────────────────────────────
# kotlinx-serialization resolves serializers by reflection on the synthetic
# `Companion.serializer()` and `$$serializer` members of the generated classes.
# R8 prunes them (no static reference) and the SDK then fails on the first call
# with "Serializer for class … is not found". The models are ~600 classes;
# keeping them is the price of end-to-end typing (REQ-002).
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keep,includedescriptorclasses class org.jellyfin.sdk.model.**$$serializer { *; }
-keepclassmembers class org.jellyfin.sdk.model.** {
    *** Companion;
}
-keepclasseswithmembers class org.jellyfin.sdk.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ── slf4j-nop (SLF4J 2.0 ServiceLoader provider) ─────────────────────────────────────
# The SDK logs through kotlin-logging→slf4j; without a runtime backend it raises
# NoClassDefFoundError while loading the class (see docs/claude-code-reference.md).
# SLF4J 2.0 resolves `NOPServiceProvider` via `ServiceLoader`, so R8 must keep it.
-keep class org.slf4j.helpers.** { *; }
-keep class org.slf4j.nop.** { *; }
-keep class * implements org.slf4j.spi.SLF4JServiceProvider { *; }

# ── Coroutines: debug diagnostics are pruned cleanly ─────────────────────────────────
-dontwarn kotlinx.coroutines.debug.**
