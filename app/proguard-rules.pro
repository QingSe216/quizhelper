# Keep default rules. Add project-specific rules here if needed.

# 悬浮窗布局 overlay_window.xml 里按类名 inflate 的自定义 View，不能被 R8 裁剪/改名
-keep class com.example.quizhelper.overlay.ToggleSwitchView { *; }

# ML Kit 文字识别（学习通 OCR 兜底）：保留入口类，避免压缩后识别失败
-keep class com.google.mlkit.vision.text.** { *; }
-keep class com.google.mlkit.vision.common.** { *; }
-keep class com.google.mlkit.common.** { *; }
