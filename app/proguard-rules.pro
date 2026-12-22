# SuperPaste 未启用资源混淆白名单以外的特殊规则，以下为保底项

# SQLCipher 通过 JNI 调原生库，类名与方法名必须原样保留
-keep class net.zetetic.database.** { *; }
-keepclassmembers class * { native <methods>; }

# Room 生成的 _Impl 由框架按名字反射加载
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao class *
