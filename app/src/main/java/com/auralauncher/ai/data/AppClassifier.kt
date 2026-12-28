package com.auralauncher.ai.data

import android.content.pm.ApplicationInfo
import android.os.Build
import com.auralauncher.ai.model.AppCategory

/**
 * Pure-Kotlin high-accuracy app classifier tuned for Chinese + global Android apps.
 * Covers 250+ keywords, OEM package prefixes, and Android ApplicationInfo.category fallback
 * so almost no real app is wrongly dumped into [AppCategory.OTHER].
 */
object AppClassifier {

    private val aiKeywords = arrayOf(
        "deepseek", "gemini", "bard", "chatgpt", "openai", "claude", "anthropic",
        "perplexity", "copilot", "grok", "poe", "muse", "qwen", "tongyi", "qianwen",
        "doubao", "moonshot", "kimi", "yuanbao", "hunyuan", "yiyan", "ernie",
        "chatglm", "zhipu", "qingyan", "minimax", "hailuo", "jimeng", "kling",
        "midjourney", "notebooklm", "lovart", "cici", "character.ai", "monica",
        "千问", "通义", "豆包", "元宝", "文心", "智谱", "清言", "海螺", "即梦",
        "可灵", "讯飞星火", "星火", "天工", "大模型", "智能体", "ai助手"
    )

    private val communicationKeywords = arrayOf(
        "tencent.mm", "mobileqq", "tencent.tim", "whatsapp", "telegram", "tg.",
        "discord", "slack", "dingtalk", "feishu", "lark", "wework", "tencent.wework",
        "weibo", "xiaohongshu", "xhs", "zhihu", "douban", "tieba", "coolapk",
        "hupu", "nga", "v2ex", "reddit", "twitter", "x.com", "facebook",
        "instagram", "threads", "bluesky", "snapchat", "mastodon", "line.",
        "kakao", "signal", "messenger", "maimai", "momo", "tantan", "soul",
        "dialer", "telecom", "incallui", "contacts", "mms", "messaging", "sms",
        "微信", "qq", "钉钉", "飞书", "企业微信", "小红书", "微博", "知乎", "豆瓣",
        "贴吧", "酷安", "虎扑", "脉脉", "陌陌", "探探", "电话", "拨号", "短信",
        "信息", "联系人", "通讯录", "聊天", "论坛", "社区", "交友", "社交"
    )

    private val financeKeywords = arrayOf(
        "alipay", "eg.android.alipay", "unionpay", "paypal", "wise", "revolut",
        "icbc", "cmb", "ccb", "abc", "boc", "comm", "psbc", "cib", "citic", "spdb",
        "ceb", "cmbc", "pingan", "cgb", "hxb", "webank", "mybank", "bank", "wallet",
        "hexin", "10jqka", "eastmoney", "futu", "xueqiu", "antfortune", "jr.jd",
        "finance", "money", "stock", "invest", "fund", "insurance", "credit", "tax",
        "jizhang", "feidee", "qianji", "shark", "expense", "billing",
        "支付宝", "云闪付", "银行", "钱包", "支付", "证券", "券商", "基金", "股票",
        "同花顺", "东方财富", "富途", "雪球", "蚂蚁财富", "京东金融", "理财",
        "保险", "税务", "个税", "个人所得税", "记账", "随手记", "鲨鱼记账", "钱迹",
        "期货", "贷款", "信用", "财经", "金融", "农行", "工行", "建行", "中行", "招行",
        "交行", "邮储", "浦发", "兴业", "中信", "光大", "民生", "平安", "广发"
    )

    private val shoppingAndLifeKeywords = arrayOf(
        "taobao", "tmall", "jingdong", "jd.app", "pinduoduo", "xunmeng", "xianyu",
        "idlefish", "dewu", "shizhuang", "vipshop", "suning", "meituan", "ele.me",
        "dianping", "amazon", "ebay", "hema", "freshippo", "dingdong", "pupu",
        "sams", "walmart", "luckin", "starbucks", "mixue", "heytea", "mcdonalds",
        "kfc", "cainiao", "sf-express", "sfexpress", "zto", "yto", "yunda", "sto",
        "jtexpress", "ems", "express", "delivery", "shop", "mall", "store",
        "tmri", "gov", "health", "fitness", "keep", "boohee", "sleep", "medical",
        "hospital", "dxy", "zhipin", "boss", "zhaopin", "51job", "liepin", "lagou",
        "ke.com", "lianjia", "ziroom", "58.com", "xiachufang", "maoyan", "damai",
        "淘宝", "天猫", "京东", "拼多多", "闲鱼", "得物", "唯品会", "苏宁", "美团",
        "饿了么", "大众点评", "盒马", "叮咚", "朴朴", "山姆", "永辉", "瑞幸", "星巴克",
        "蜜雪", "喜茶", "霸王茶姬", "奈雪", "麦当劳", "肯德基", "菜鸟", "顺丰", "中通",
        "圆通", "韵达", "申通", "极兔", "邮政", "快递", "外卖", "超市", "生鲜", "商城",
        "购物", "团购", "买菜", "猫眼", "淘票票", "大麦", "交管", "政务", "医保", "社保",
        "反诈", "挂号", "医院", "药店", "健康", "医疗", "运动", "健身", "薄荷", "睡眠",
        "美食", "菜谱", "下厨房", "租房", "贝壳", "链家", "自如", "招聘", "求职",
        "直聘", "智联", "前程无忧", "猎聘", "拉勾", "装修", "生活", "服务", "营业厅",
        "移动", "联通", "电信", "电网", "水电", "燃气", "物业", "小米商城", "华为商城"
    )

    private val travelKeywords = arrayOf(
        "autonavi", "amap", "baidumap", "tencent.map", "google.android.apps.maps",
        "waze", "didi", "hellobike", "qingju", "caocao", "t3go", "12306", "ctrip",
        "qunar", "tongcheng", "elong", "fliggy", "mafengwo", "tuniu", "huazhu",
        "atour", "uber", "lyft", "grab", "maps", "transit", "metro", "subway",
        "bus", "parking", "flight", "airline", "hotel", "travel", "trip", "nav",
        "nio", "xpeng", "lixiang", "byd", "tesla", "zeekr", "lynkco", "geely",
        "高德", "地图", "导航", "滴滴", "打车", "哈啰", "青桔", "曹操", "首汽",
        "铁路", "高铁", "火车", "航班", "航旅纵横", "飞常准", "航空", "机场",
        "携程", "去哪儿", "同程", "飞猪", "马蜂窝", "途牛", "酒店", "民宿", "华住",
        "亚朵", "锦江", "地铁", "公交", "停车", "充电", "桩", "蔚来", "小鹏", "理想",
        "比亚迪", "特斯拉", "极氪", "领克", "吉利", "汽车", "车机", "出行", "旅游", "景点"
    )

    private val mediaKeywords = arrayOf(
        "bilibili", "danmaku", "aweme", "douyin", "tiktok", "kuaishou", "gifmaker",
        "ixigua", "youku", "iqiyi", "qqlive", "hunantv", "mgtv", "migu", "cctv",
        "cloudmusic", "qqmusic", "kugou", "kuwo", "soda", "luna", "ximalaya",
        "xiaoyuzhou", "lizhi", "douyu", "huya", "twitch", "spotify", "youtube",
        "netflix", "disney", "plex", "emby", "jellyfin", "kodi", "vlc", "mxtech",
        "potplayer", "jianying", "capcut", "meitu", "xingtu", "lightroom", "snapseed",
        "b612", "polarr", "vsco", "music", "video", "movie", "media", "podcast",
        "radio", "player", "gallery", "photos", "album", "comic", "manga", "anime",
        "picacg", "copymanga", "live", "stream", "audio",
        "哔哩", "b站", "抖音", "快手", "西瓜视频", "爱奇艺", "优酷", "腾讯视频",
        "芒果", "咪咕", "央视", "网易云", "汽水音乐", "酷狗", "酷我", "喜马拉雅",
        "小宇宙", "荔枝", "斗鱼", "虎牙", "直播", "剪映", "美图", "醒图", "轻颜",
        "黄油相机", "泼辣", "修图", "剪辑", "音乐", "视频", "电影", "剧集", "电视",
        "播客", "听书", "漫画", "动漫", "追番", "相册", "图库", "播放器", "影音", "电台", "k歌"
    )

    private val educationKeywords = arrayOf(
        "weread", "fanqie", "qidian", "jjwxc", "shuqi", "qimao", "ireader", "kindle",
        "moonreader", "legado", "reader", "book", "novel", "fenbi", "offcn", "huatu",
        "xueersi", "zuoyebang", "yuantiku", "baicizhan", "maimemo", "bbdc", "shanbay",
        "duolingo", "eusoft", "eudic", "youdao.dict", "kingsoft.powerword", "chaoxing",
        "xuexi", "zhihuishu", "icourse", "mooc", "igetget", "cnki", "wanfang", "jiakao",
        "dict", "translate", "study", "learn", "exam", "course", "edu", "homework",
        "wiki", "coursera", "udemy", "anki", "flashcard", "paper", "scholar",
        "微信读书", "番茄小说", "起点", "晋江", "书旗", "七猫", "掌阅", "阅读", "小说",
        "图书", "书城", "电子书", "粉笔", "中公", "华图", "学而思", "作业帮", "小猿",
        "百词斩", "墨墨", "不背单词", "扇贝", "多邻国", "欧路", "词典", "翻译",
        "学习通", "超星", "智慧树", "慕课", "得到", "公开课", "知网", "万方", "驾考",
        "驾校", "题库", "考试", "背单词", "课程", "大学", "英语", "数学", "学术",
        "论文", "教育", "学习", "强国", "朗读", "课堂", "教辅", "刷题", "书架"
    )

    private val productivityKeywords = arrayOf(
        "wps", "office", "microsoft", "word", "excel", "powerpoint", "onenote",
        "docs", "sheets", "slides", "notion", "obsidian", "evernote", "logseq",
        "flomo", "mubu", "yuque", "shimo", "youdao", "mail", "email", "outlook",
        "gmail", "foxmail", "qqmail", "calendar", "notes", "memo", "todo", "ticktick",
        "dida", "forest", "focus", "pomodoro", "xmind", "mindmap", "pdf", "camscanner",
        "baimiao", "scan", "ocr", "meeting", "wemeet", "zoom", "teams", "webex",
        "baidunetdisk", "alipan", "adrive", "115", "onedrive", "dropbox", "jianguoyun",
        "xunlei", "cloud", "drive", "pan", "sync", "resume", "print", "kanban", "trello",
        "asana", "linear", "jira", "confluence", "figma", "canva",
        "文档", "表格", "幻灯片", "演示", "邮箱", "邮件", "日历", "笔记", "备忘",
        "便签", "清单", "待办", "专注", "番茄", "思维导图", "扫描", "网盘", "云盘",
        "会议", "协作", "办公", "石墨", "语雀", "印象笔记", "幕布", "滴答", "迅雷",
        "坚果云", "夸克网盘", "阿里云盘", "百度网盘", "简历", "打印", "日程", "效率"
    )

    private val gamesKeywords = arrayOf(
        "mihoyo", "hoyoverse", "genshin", "yuanshen", "starrail", "honkai", "zenless",
        "tmgp", "sgame", "pubg", "lol", "minecraft", "miniworld", "supercell",
        "clash", "brawlstars", "steam", "taptap", "epic", "unity", "unreal",
        "game", "gamer", "arcade", "chess", "mahjong", "poker", "card", "rpg",
        "emulator", "retroarch", "ppsspp", "dolphin", "citra", "yuzu", "egg", "sky",
        "hypergryph", "arknights", "netease.onmyoji", "idv", "hearthstone", "xiaoheihe",
        "原神", "崩坏", "星穹铁道", "绝区零", "王者", "和平精英", "英雄联盟", "金铲铲",
        "蛋仔", "光遇", "明日方舟", "第五人格", "阴阳师", "炉石", "我的世界", "迷你世界",
        "部落冲突", "皇室战争", "荒野乱斗", "游戏", "手游", "电玩", "象棋", "围棋",
        "麻将", "斗地主", "棋牌", "模拟器", "小黑盒", "游民", "游侠", "联机"
    )

    private val toolsKeywords = arrayOf(
        "browser", "chrome", "firefox", "edge", "safari", "opera", "brave", "vivaldi",
        "via", "quark", "ucmobile", "uc.", "camera", "clock", "deskclock", "alarm",
        "timer", "calculator", "calc", "file", "files", "explorer", "solidexplorer",
        "estrongs", "mixplorer", "mt2", "zarchiver", "rar", "zip", "archive",
        "weather", "compass", "level", "flashlight", "torch", "recorder", "soundrecorder",
        "remote", "mijia", "smarthome", "tuya", "smartlife", "router", "nas", "synology",
        "ugreen", "zspace", "fnos", "v2ray", "mihomo", "flclash", "clashmeta", "nekobox",
        "singbox", "shadowrocket", "wireguard", "tailscale", "zerotier", "vpn", "proxy",
        "ssh", "termux", "termius", "github", "gitlab", "shizuku", "scene", "adb",
        "lsposed", "magisk", "kernelsu", "apatch", "speedtest", "ping", "wifi",
        "bluetooth", "nfc", "bitwarden", "1password", "keepass", "authenticator", "otp",
        "download", "torrent", "magnet", "keyboard", "inputmethod", "sogou", "gboard",
        "iflytek", "wetype", "eda", "jlc", "easyeda", "arduino", "stm32", "mqtt",
        "浏览器", "夸克", "悟空", "相机", "时钟", "闹钟", "计时", "计算器", "换算",
        "文件", "管理", "解压", "压缩", "天气", "指南针", "水平仪", "手电", "录音",
        "遥控", "米家", "智能家居", "涂鸦", "小度", "天猫精灵", "路由", "极空间", "群晖",
        "飞牛", "绿联", "抓包", "测速", "密码", "验证器", "下载", "种子", "磁力",
        "输入法", "搜狗", "讯飞输入", "立创", "嘉立创", "电路", "串口", "开发者",
        "工具", "助手", "检测", "清理", "扫描仪", "二维码", "秒表", "日出", "湿度",
        "终端", "网络", "加速", "加速器", "梯子", "代理", "传输", "互传", "投屏",
        "镜子", "尺子", "分贝", "温度计", "手写", "绘图", "画板", "截图", "录屏", "剪贴板"
    )

    private val systemKeywords = arrayOf(
        "settings", "systemui", "packageinstaller", "securitycenter", "appstore",
        "market", "vending", "f-droid", "fdroid", "coolmarket", "theme", "wallpaper",
        "launcher", "backup", "clone", "updater", "upgrade", "permission", "battery",
        "powermanager", "cleaner", "feedback", "bugreport", "stk", "sim", "provision",
        "设置", "安全中心", "手机管家", "管家", "应用商店", "软件商店", "应用市场",
        "应用宝", "主题", "壁纸", "桌面", "备份", "换机", "克隆", "升级", "更新",
        "权限", "电池", "省电", "反馈", "服务", "系统", "sim卡", "日历服务", "云服务",
        "账号", "账户", "隐私", "安全", "锁屏", "指纹", "人脸"
    )

    fun classify(pkg: String, label: String, infoCategory: Int = ApplicationInfo.CATEGORY_UNDEFINED): AppCategory {
        val p = pkg.lowercase()
        val l = label.lowercase()

        fun matches(words: Array<String>): Boolean {
            for (w in words) {
                if (p.contains(w) || l.contains(w)) return true
            }
            return false
        }

        return when {
            matches(aiKeywords) -> AppCategory.AI
            // Specific overrides before broad substrings (e.g. 微信输入法 / 微信读书 / FlClash / 百度网盘)
            (p.contains("flclash") || p.contains("follow.clash") || p.contains("clashmeta") || p.contains("clash.meta") || p.contains("clashverge") || p.contains("v2ray") || p.contains("nekobox") || p.contains("singbox") || p.contains("shadowrocket")) -> AppCategory.TOOLS
            (l.contains("输入法") || p.contains("wetype") || p.contains("inputmethod")) -> AppCategory.TOOLS
            (l.contains("网盘") || l.contains("云盘") || p.contains("baidunetdisk") || p.contains("alipan")) -> AppCategory.PRODUCTIVITY
            matches(educationKeywords) -> AppCategory.EDUCATION
            matches(financeKeywords) -> AppCategory.FINANCE
            matches(travelKeywords) -> AppCategory.TRAVEL
            matches(gamesKeywords) -> AppCategory.GAMES
            matches(communicationKeywords) -> AppCategory.COMMUNICATION
            matches(shoppingAndLifeKeywords) -> AppCategory.SHOPPING
            matches(mediaKeywords) -> AppCategory.MEDIA
            matches(productivityKeywords) -> AppCategory.PRODUCTIVITY
            matches(systemKeywords) -> AppCategory.SYSTEM
            matches(toolsKeywords) -> AppCategory.TOOLS
            else -> when (infoCategory) {
                ApplicationInfo.CATEGORY_GAME -> AppCategory.GAMES
                ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_IMAGE -> AppCategory.MEDIA
                ApplicationInfo.CATEGORY_SOCIAL -> AppCategory.COMMUNICATION
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> AppCategory.PRODUCTIVITY
                ApplicationInfo.CATEGORY_NEWS -> AppCategory.EDUCATION
                ApplicationInfo.CATEGORY_MAPS -> AppCategory.TRAVEL
                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && infoCategory == ApplicationInfo.CATEGORY_ACCESSIBILITY) {
                        AppCategory.TOOLS
                    } else {
                        classifyByVendorPrefix(p)
                    }
                }
            }
        }
    }

    private fun classifyByVendorPrefix(p: String): AppCategory = when {
        p.startsWith("com.android.") || p.startsWith("com.miui.") || p.startsWith("com.xiaomi.") ||
            p.startsWith("com.coloros.") || p.startsWith("com.oplus.") || p.startsWith("com.vivo.") ||
            p.startsWith("com.bbk.") || p.startsWith("com.huawei.") || p.startsWith("com.hihonor.") ||
            p.startsWith("com.samsung.") || p.startsWith("com.meizu.") || p.startsWith("com.oneplus.") ||
            p.startsWith("com.qualcomm.") || p.startsWith("com.mediatek.") -> AppCategory.SYSTEM
        p.startsWith("com.google.android.") -> AppCategory.TOOLS
        else -> AppCategory.OTHER
    }
}
