# Pexiov proguard 规则（release 开 R8 full mode：isMinifyEnabled / isShrinkResources）
#
# 原则：每条 -keep 必须能回答「哪个类的哪个方法，通过什么字符串反射调用？」
# 没有反射入口的宽泛 -keep 一律不要加。
#
# 目前确认的唯一反射入口：
#   FavoritesStore 用 Gson 把 List<Illust> 存进 SharedPreferences（"items" 键），
#   Illust 是 Kotlin data class，字段名靠 Gson 反射匹配 → 字段名与无参构造不能混淆/裁剪。

# 剥掉 release 里的调试日志（保留 w/e/wtf）
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Gson 需要保留泛型签名与注解
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod

# Gson 序列化的数据模型
-keep class com.nexio.pixiv.data.Illust { *; }
-keep class com.nexio.pixiv.data.PixivUser { *; }
-keep class com.nexio.pixiv.data.SearchBatch { *; }
-keep class com.nexio.pixiv.data.RecommendedTag { *; }

# PixShaft 数据接口的响应模型（Gson 反射按 @SerializedName 取字段，见 data/PixShaftApi.kt）
-keep class com.nexio.pixiv.data.PixShaftWork { *; }
-keep class com.nexio.pixiv.data.PixShaftFeed { *; }
-keep class com.nexio.pixiv.data.PixShaftArtist { *; }
-keep class com.nexio.pixiv.data.PixShaftArtists { *; }
-keep class com.nexio.pixiv.data.PixShaftArtistRank { *; }
-keep class com.nexio.pixiv.data.PixShaftArtistRankFeed { *; }

# Room 生成的工作数据库实现（WorkManager 的 WorkDatabase_Impl）由 Room 反射实例化；
# Room 2.6.1 只保留了类本身，R8 full mode 仍会裁掉无参构造，启动 WorkManager 时直接崩。
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}

# JNI exports reference this name directly.
-keep class com.nexio.pixiv.data.LocalTranslation { native <methods>; }
