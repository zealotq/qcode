# 阶段 0c：R8 full mode + 资源缩减的 keep 规则。
#
# 出货的是 debug 包（本机无正式签名钥匙，沿用 debug 路线 assembleDebug），R8 开在 debug buildType 上。
# dex 41.1MB（Stored 不压缩，Compose 占 ~32MB）→ R8 full mode 典型缩 30-50%，省 ~13-21MB。
# 依赖很瘦（无 Hilt、无 Room），okhttp / Chaquopy 17.2 / kotlinx-serialization 都自带 consumer keep
# 规则（AGP 自动并入），这里只补 R8 摇树摇不掉、或 JNI/反射路径要保的。

# ── JNI（关键）：NodeRuntime.nativeStart 的绑定名
#    Java_io_github_jackwener_dsh_engine_NodeRuntime_nativeStart 写死在预编译的 libdshengine.so 里
#    （DSH-Android 同包同名技巧复用——NodeRuntime.kt 在 io.github.jackwener.dsh.engine 包，放一个
#    同包同名的类即可复用预编译库、不需 NDK）。类名/方法名/签名被摇掉或混淆，引擎进程就起不来。
#    proguard-android-optimize.txt 的 `native <methods>` 规则保了名字，这里整类保住更稳。
-keep class io.github.jackwener.dsh.engine.NodeRuntime { *; }

# ── 引擎/数据层：EngineService / PythonService 是 manifest 组件（R8 自动保），但 AdbController /
#    EngineEnv / EngineInstaller / BrowserBridgeClient / EngineModules / AdbBootReceiver 这些被
#    AppModel 按类型引用、且引擎包小（~12 文件），整包保住换确定性（dex 大头是 Compose，这里不心疼）。
-keep class com.qcode.zcode.engine.** { *; }

# ── kotlinx-serialization：当前 App 没有 @Serializable（RPC 走手写 RpcCodec），但库的反射路径
#    （serializer 查找、Companion）保一下，将来加 @Serializable 数据类不用回头补。
-keepattributes *Annotation*, InnerClasses, EnclosingMethod
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class ** {
    @kotlinx.serialization.Serializable <fields>;
}