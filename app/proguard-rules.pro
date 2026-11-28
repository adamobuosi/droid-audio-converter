# Regras ProGuard/R8 (minificação desativada por padrão)
# ffmpeg-kit é usado por reflexão nas classes nativas
-keep class com.arthenica.ffmpegkit.** { *; }
