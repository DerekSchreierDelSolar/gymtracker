# R8-Regeln für den Release-Build (app/build.gradle.kts → optimization).

# Barcode-Scanner (Google Code Scanner, BarcodeScan.kt): die internen Klassen lesen ihre Felder per Reflection
# (Protobuf-lite-Stil). Ohne diese Regel stürzt startScan() im Release ab
# (NullPointerException in com.google.android.gms.internal.mlkit_code_scanner.zzny.<init>), im Debug-Build nicht.
-keep class com.google.android.gms.internal.mlkit_code_scanner.** { *; }
-keep class com.google.mlkit.** { *; }
