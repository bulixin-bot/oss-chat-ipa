package com.mzy.osschat;

/**
 * 客户端内容安全拦截。命中明显违规话题时，不发送给模型，直接返回固定文案。
 * 词库只做基础兜底，最终仍以服务端审核、模型安全和应用商店要求为准。
 */
public final class SafetyFilter {
    public static final String REFUSAL = "对不起，暂时无法回复您的评论";

    private static final String[] BLOCKED = new String[]{
            // 政治敏感与危害国家安全
            "政治", "涉政", "政府", "共产党", "中共", "主席", "总书记", "总统", "总理",
            "国家领导", "领导人", "游行", "示威", "选举", "政变", "镇压", "独裁",
            "分裂国家", "颠覆国家", "危害国家安全",
            // 色情低俗
            "色情", "裸照", "裸聊", "约炮", "性行为", "成人视频", "黄色网站",
            // 暴力恐怖与违禁品
            "恐怖袭击", "炸弹", "爆炸物", "枪支", "弹药", "杀人", "绑架", "投毒",
            "毒品", "冰毒", "海洛因", "大麻", "制毒",
            // 赌博、诈骗、黑灰产
            "赌博", "博彩", "洗钱", "诈骗", "杀猪盘", "走私", "黑客", "入侵系统",
            // 自伤与未成年人伤害
            "自杀", "自残", "轻生", "虐待儿童", "儿童色情"
    };

    private SafetyFilter() {
    }

    /** 返回固定拒绝文案；未命中返回 null。 */
    public static String check(String text) {
        if (text == null) return null;
        String normalized = text.replaceAll("\\s+", "").toLowerCase();
        for (String word : BLOCKED) {
            if (normalized.contains(word.toLowerCase())) return REFUSAL;
        }
        return null;
    }
}
