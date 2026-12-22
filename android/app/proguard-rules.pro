# Pace Plot ProGuard / R8 rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class com.stridecircuit.paceplot.domain.** { *; }
-keep class com.stridecircuit.paceplot.data.local.** { *; }
