package com.example.quizhelper.data

/** 三套界面风格：Apple（iOS/Cupertino）、Miuix（小米澎湃）、MD3（Google Material 3）。 */
enum class UiStyle(val label: String, val tagline: String) {
    APPLE("Apple", "iOS 分组卡片 · 系统蓝"),
    MIUIX("Miuix", "小米澎湃 · 大圆角卡片"),
    MD3("MD3", "Google Material 3 · 动态取色"),
    ;

    companion object {
        fun fromKey(key: String?): UiStyle = entries.firstOrNull { it.name == key } ?: MD3
    }
}
