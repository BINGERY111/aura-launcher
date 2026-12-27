package com.auralauncher.ai.ai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object AiToolRegistry {

    val sensitiveTools: Set<String> = emptySet()

    fun displayTitleFor(toolName: String): String = when (toolName) {
        "open_app" -> "打开应用"
        "list_installed_apps" -> "查询已装应用"
        "search_contacts" -> "查询联系人"
        "make_phone_call" -> "拨打电话"
        "send_sms" -> "编辑短信"
        "toggle_flashlight" -> "手电筒控制"
        "set_volume" -> "调节音量"
        "set_ringer_mode" -> "切换响铃模式"
        "set_brightness" -> "调节屏幕亮度"
        "open_system_panel" -> "打开系统设置面板"
        "set_alarm" -> "设置闹钟"
        "set_timer" -> "设置倒计时"
        "create_calendar_event" -> "创建日历日程"
        "media_control" -> "媒体播放控制"
        "open_navigation" -> "地图导航"
        "web_search" -> "网页搜索"
        "open_url" -> "打开链接"
        "get_device_status" -> "获取手机状态"
        "get_unread_notifications" -> "读取未读通知"
        "read_current_screen" -> "读取当前屏幕内容"
        "create_memo" -> "保存速记备忘"
        "list_memos" -> "查看备忘录"
        "manage_desktop" -> "编辑桌面布局"
        "organize_desktop" -> "AI 智能整理桌面"
        "calculate" -> "数学计算"
        else -> toolName
    }

    val toolsSchema: JsonArray by lazy {
        buildJsonArray {
            add(tool("open_app", "按应用名称、拼音或包名打开手机上已安装的应用。",
                props = mapOf("query" to strProp("应用名、拼音或包名，例如 '微信'、'wx'、'高德地图'")),
                required = listOf("query")
            ))
            add(tool("list_installed_apps", "列出用户手机上已安装的应用，支持按关键词或分类筛选。",
                props = mapOf(
                    "query" to strProp("可选搜索词"),
                    "category" to strProp("可选分类，如 通讯社交、效率办公、影音娱乐、金融支付、游戏、实用工具")
                )
            ))
            add(tool("search_contacts", "在手机通讯录中按姓名或号码查找联系人。",
                props = mapOf("query" to strProp("联系人姓名或手机号片段")),
                required = listOf("query")
            ))
            add(tool("make_phone_call", "拨打电话或打开拨号盘，支持姓名或电话号码。",
                props = mapOf(
                    "target" to strProp("联系人姓名或电话号码"),
                    "direct_call" to boolProp("是否直接呼出（默认 false，仅打开拨号界面）")
                ),
                required = listOf("target")
            ))
            add(tool("send_sms", "打开短信编辑页面并预填收件人与短信正文。",
                props = mapOf(
                    "recipient" to strProp("收件人姓名或手机号"),
                    "message" to strProp("短信内容")
                ),
                required = listOf("recipient", "message")
            ))
            add(tool("toggle_flashlight", "打开或关闭手机后置手电筒。",
                props = mapOf("enabled" to boolProp("true 为打开，false 为关闭；不传则切换状态"))
            ))
            add(tool("set_volume", "调节手机媒体、铃声、闹钟或通知音量。",
                props = mapOf(
                    "stream" to enumProp("音频通道", listOf("media", "ring", "alarm", "notification", "call")),
                    "level_percent" to intProp("目标音量百分比 0-100")
                ),
                required = listOf("stream", "level_percent")
            ))
            add(tool("set_ringer_mode", "切换手机响铃、振动或静音模式。",
                props = mapOf("mode" to enumProp("模式", listOf("normal", "vibrate", "silent"))),
                required = listOf("mode")
            ))
            add(tool("set_brightness", "调节手机屏幕亮度百分比（5-100）。",
                props = mapOf("level_percent" to intProp("目标亮度百分比 5-100")),
                required = listOf("level_percent")
            ))
            add(tool("open_system_panel", "打开系统设置或快捷面板（Wi-Fi、蓝牙、网络、音量、NFC、电池、显示、默认应用等）。",
                props = mapOf("panel" to enumProp("系统面板", listOf(
                    "wifi", "internet", "bluetooth", "volume", "nfc", "display",
                    "battery", "location", "apps", "default_apps", "notifications", "settings"
                ))),
                required = listOf("panel")
            ))
            add(tool("set_alarm", "设置系统闹钟（24小时制）。",
                props = mapOf(
                    "hour" to intProp("小时 0-23"),
                    "minute" to intProp("分钟 0-59"),
                    "message" to strProp("闹钟备注")
                ),
                required = listOf("hour", "minute")
            ))
            add(tool("set_timer", "设置系统倒计时（单位：秒）。",
                props = mapOf(
                    "seconds" to intProp("倒计时秒数"),
                    "message" to strProp("倒计时标签")
                ),
                required = listOf("seconds")
            ))
            add(tool("create_calendar_event", "在系统日历中创建日程提醒。",
                props = mapOf(
                    "title" to strProp("日程标题"),
                    "offset_minutes_from_now" to intProp("距现在多少分钟后开始（默认 60）"),
                    "duration_minutes" to intProp("持续分钟数（默认 60）"),
                    "description" to strProp("日程详情")
                ),
                required = listOf("title")
            ))
            add(tool("media_control", "控制当前后台音乐或视频播放（播放、暂停、切歌）。",
                props = mapOf("action" to enumProp("播放动作", listOf("play", "pause", "toggle", "next", "previous"))),
                required = listOf("action")
            ))
            add(tool("open_navigation", "调用地图应用导航前往指定目的地。",
                props = mapOf("destination" to strProp("目的地名称或地址")),
                required = listOf("destination")
            ))
            add(tool("web_search", "打开浏览器进行网页搜索。",
                props = mapOf("query" to strProp("搜索关键词")),
                required = listOf("query")
            ))
            add(tool("open_url", "在浏览器中打开指定网页链接。",
                props = mapOf("url" to strProp("完整或域名形式的 URL")),
                required = listOf("url")
            ))
            add(tool("get_device_status", "获取当前时间、电池电量、网络状态、音量、桌面概览等信息。", props = emptyMap()))
            add(tool("get_unread_notifications", "读取当前系统状态栏中的所有活跃通知，便于向用户总结重要消息。",
                props = mapOf("app_filter" to strProp("可选，按应用名过滤通知"))
            ))
            add(tool("read_current_screen", "读取通过系统默认助理安全传入的当前屏幕文字内容，用于总结或翻译。", props = emptyMap()))
            add(tool("create_memo", "保存一条本地 AI 速记备忘。",
                props = mapOf(
                    "title" to strProp("备忘标题"),
                    "content" to strProp("备忘正文")
                ),
                required = listOf("title", "content")
            ))
            add(tool("list_memos", "查看已保存的所有本地速记备忘。", props = emptyMap()))
            add(tool("manage_desktop", "直接执行单步桌面管理操作：固定到 Dock、移出 Dock、隐藏到隐私空间、取消隐藏、创建文件夹、或回滚到上一次布局快照。",
                props = mapOf(
                    "action" to enumProp("桌面操作", listOf(
                        "pin_to_dock", "remove_from_dock", "hide_app", "unhide_app",
                        "create_folder", "restore_last_snapshot"
                    )),
                    "app_query" to strProp("目标应用名称（单应用操作时必填）"),
                    "folder_name" to strProp("文件夹名称（create_folder 时必填）"),
                    "app_queries" to strArrayProp("应用名称列表（create_folder 时必填）")
                ),
                required = listOf("action")
            ))
            add(tool("organize_desktop", "根据用户自然语言要求全面智能整理整个手机桌面（自动分类建文件夹、调整首页与 Dock、极简化等），并弹出可视化预览供用户一键应用或回滚。",
                props = mapOf("instruction" to strProp("用户的整理需求描述，如 '把常用放第一页，其他按工作社交影音工具建文件夹'")),
                required = listOf("instruction")
            ))
            add(tool("calculate", "精确计算数学算式。",
                props = mapOf("expression" to strProp("数学表达式，如 '(128 + 56) * 3.5 / 2'")),
                required = listOf("expression")
            ))
        }
    }

    private fun tool(
        name: String,
        description: String,
        props: Map<String, JsonObject>,
        required: List<String> = emptyList()
    ): JsonObject = buildJsonObject {
        put("type", "function")
        put("function", buildJsonObject {
            put("name", name)
            put("description", description)
            put("parameters", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    props.forEach { (k, v) -> put(k, v) }
                })
                if (required.isNotEmpty()) {
                    put("required", buildJsonArray { required.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                }
            })
        })
    }

    private fun strProp(desc: String) = buildJsonObject {
        put("type", "string")
        put("description", desc)
    }

    private fun intProp(desc: String) = buildJsonObject {
        put("type", "integer")
        put("description", desc)
    }

    private fun boolProp(desc: String) = buildJsonObject {
        put("type", "boolean")
        put("description", desc)
    }

    private fun enumProp(desc: String, values: List<String>) = buildJsonObject {
        put("type", "string")
        put("description", desc)
        put("enum", buildJsonArray { values.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
    }

    private fun strArrayProp(desc: String) = buildJsonObject {
        put("type", "array")
        put("description", desc)
        put("items", buildJsonObject { put("type", "string") })
    }
}
