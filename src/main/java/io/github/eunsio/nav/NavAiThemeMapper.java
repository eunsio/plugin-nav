package io.github.eunsio.nav;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;

/**
 * 把模型返回的主题样式 JSON「宽容合并」到当前主题：
 * 只接受 {@link NavConfig.Theme} 的白名单字段，非法值/未知字段（含任何 CSS/脚本/站点数据）一律忽略并记警告；
 * 模型没给出的字段保持原值（局部合并），改动清单在合并完成后相对基准主题逐项比对得到。
 * 同时计算配色对比度问题（用于自动修正一次）与软提示。纯数据逻辑，不依赖 AI Foundation 类型，便于单元测试。
 */
final class NavAiThemeMapper {

    /** 允许模型修改的字段（不含 preset 与 allowVisitorOverride：前者由后台写 custom，后者是站点策略）。 */
    private static final Set<String> KNOWN_FIELDS = Set.of(
        "defaultMode", "light", "dark", "radius", "card", "density",
        "columns", "maxWidth", "background", "font", "motion", "showSearch");

    private static final Set<String> MODES = Set.of("system", "light", "dark");
    private static final Set<String> RADII = Set.of("none", "sm", "md", "lg");
    private static final Set<String> CARDS = Set.of("soft", "outline", "solid", "ghost");
    private static final Set<String> DENSITIES = Set.of("compact", "normal", "cozy");
    private static final Set<String> BACKGROUNDS = Set.of("gradient", "plain", "grid", "dots");
    private static final Set<String> FONTS = Set.of("system", "serif", "round", "mono");
    private static final Set<Integer> COLUMNS = Set.of(0, 4, 5, 6);
    private static final Set<Integer> MAX_WIDTHS = Set.of(960, 1120, 1280, 1440);
    private static final Set<String> COLOR_KEYS = Set.of("accent", "bgTop", "bgBottom");

    /** 建议达到的对比度（自动修正一次的目标）与最低可接受对比度。 */
    static final double CONTRAST_TARGET = 4.5;
    static final double CONTRAST_MIN = 3.0;

    /** 改动清单的字段顺序（与主题页控件顺序一致）。 */
    private static final String[] CHANGE_FIELDS = {
        "light.accent", "light.bgTop", "light.bgBottom",
        "dark.accent", "dark.bgTop", "dark.bgBottom",
        "defaultMode", "radius", "card", "density", "columns", "maxWidth",
        "background", "font", "motion", "showSearch"
    };

    private NavAiThemeMapper() {}

    /** 首次生成：以 base 为合并基准，返回合并后的完整主题与相对 base 的改动。 */
    static NavAiThemeResult map(NavAiRawResult raw, NavConfig.Theme base) {
        return merge(raw, base, base);
    }

    /**
     * 把模型输出合并到 current（合并起点），改动清单相对 base 计算（对比度自动修正时 current 是上一次结果）。
     */
    static NavAiThemeResult merge(NavAiRawResult raw, NavConfig.Theme base, NavConfig.Theme current) {
        List<String> warnings = collectWarnings(raw);
        String finishReason = finishReason(raw);

        Map<?, ?> map = outputMap(raw.output());
        if (map == null) {
            throw new NavAiException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "ai-invalid-output",
                "模型没有返回可用的主题样式，请重试；若持续失败请调整描述或更换模型");
        }

        NavConfig.Theme baseTheme = NavValidator.normalizeTheme(copy(base));
        NavConfig.Theme theme = NavValidator.normalizeTheme(copy(current));
        int invalid = 0;
        int unknown = 0;

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = entry.getKey() == null ? "" : String.valueOf(entry.getKey());
            Object value = entry.getValue();
            if (!KNOWN_FIELDS.contains(key)) {
                unknown++;
                continue;
            }
            switch (key) {
                case "light", "dark" -> invalid += mergeColors(
                    "light".equals(key) ? theme.getLight() : theme.getDark(), value);
                case "defaultMode" -> invalid += mergeEnum(theme.getDefaultMode(), value, MODES, theme::setDefaultMode);
                case "radius" -> invalid += mergeEnum(theme.getRadius(), value, RADII, theme::setRadius);
                case "card" -> invalid += mergeEnum(theme.getCard(), value, CARDS, theme::setCard);
                case "density" -> invalid += mergeEnum(theme.getDensity(), value, DENSITIES, theme::setDensity);
                case "background" -> invalid += mergeEnum(theme.getBackground(), value, BACKGROUNDS, theme::setBackground);
                case "font" -> invalid += mergeEnum(theme.getFont(), value, FONTS, theme::setFont);
                case "columns" -> invalid += mergeInt(theme.getColumns(), value, COLUMNS, theme::setColumns);
                case "maxWidth" -> invalid += mergeInt(theme.getMaxWidth(), value, MAX_WIDTHS, theme::setMaxWidth);
                case "motion" -> invalid += mergeBool(theme.isMotion(), value, theme::setMotion);
                case "showSearch" -> invalid += mergeBool(theme.isShowSearch(), value, theme::setShowSearch);
                default -> unknown++;
            }
        }

        if (invalid > 0) {
            addWarning(warnings, "AI 返回的部分字段取值不合法，已忽略并保持原值");
        }
        if (unknown > 0) {
            addWarning(warnings, "AI 返回了主题样式以外的字段，已忽略");
        }
        List<NavAiThemeResult.Change> changes = diff(baseTheme, theme);
        if (changes.isEmpty()) {
            throw new NavAiException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "ai-no-change",
                "AI 没有调整任何主题样式，请换一种更具体的描述（例如指定颜色、圆角或布局）后重试");
        }
        // 只要样式有改动就标记为自定义主题；视觉上若仍与某套模板一致，后台会按实际字段高亮模板
        theme.setPreset("custom");

        NavAiThemeResult.Usage usage = new NavAiThemeResult.Usage(
            Math.max(0, raw.inputTokens()), Math.max(0, raw.outputTokens()));
        return new NavAiThemeResult(copy(theme), List.copyOf(changes), List.copyOf(warnings), usage, finishReason);
    }

    /* ---------------- 字段合并 ---------------- */

    @FunctionalInterface
    private interface Setter<T> {
        void set(T value);
    }

    /** 合并 light/dark 颜色：非对象、未知键、非 #rrggbb 一律忽略并计入非法数。 */
    private static int mergeColors(NavConfig.ThemeColors target, Object value) {
        if (!(value instanceof Map<?, ?> colors)) {
            return 1;
        }
        int invalid = 0;
        for (Map.Entry<?, ?> entry : colors.entrySet()) {
            String key = entry.getKey() == null ? "" : String.valueOf(entry.getKey());
            if (!COLOR_KEYS.contains(key)) {
                invalid++;
                continue;
            }
            String color = entry.getValue() == null ? "" : String.valueOf(entry.getValue()).trim().toLowerCase(Locale.ROOT);
            if (!NavValidator.isHexColor(color)) {
                invalid++;
                continue;
            }
            switch (key) {
                case "accent" -> target.setAccent(color);
                case "bgTop" -> target.setBgTop(color);
                default -> target.setBgBottom(color);
            }
        }
        return invalid;
    }

    private static int mergeEnum(String oldValue, Object raw, Set<String> allowed, Setter<String> setter) {
        if (raw == null) {
            return 0;
        }
        String v = String.valueOf(raw).trim();
        if (!allowed.contains(v)) {
            return 1;
        }
        if (!v.equals(oldValue)) {
            setter.set(v);
        }
        return 0;
    }

    private static int mergeInt(int oldValue, Object raw, Set<Integer> allowed, Setter<Integer> setter) {
        if (raw == null) {
            return 0;
        }
        if (!(raw instanceof Number number)) {
            return 1;
        }
        double d = number.doubleValue();
        if (d != Math.rint(d) || d < Integer.MIN_VALUE || d > Integer.MAX_VALUE) {
            return 1;
        }
        int v = (int) d;
        if (!allowed.contains(v)) {
            return 1;
        }
        if (v != oldValue) {
            setter.set(v);
        }
        return 0;
    }

    private static int mergeBool(boolean oldValue, Object raw, Setter<Boolean> setter) {
        if (raw == null) {
            return 0;
        }
        if (!(raw instanceof Boolean b)) {
            return 1;
        }
        if (b != oldValue) {
            setter.set(b);
        }
        return 0;
    }

    /* ---------------- 改动清单 ---------------- */

    private static List<NavAiThemeResult.Change> diff(NavConfig.Theme base, NavConfig.Theme next) {
        List<NavAiThemeResult.Change> changes = new ArrayList<>();
        for (String field : CHANGE_FIELDS) {
            String before = rawValue(base, field);
            String after = rawValue(next, field);
            if (before.equals(after)) {
                continue;
            }
            changes.add(new NavAiThemeResult.Change(field, label(field), display(field, before), display(field, after)));
        }
        return changes;
    }

    private static String rawValue(NavConfig.Theme t, String field) {
        return switch (field) {
            case "light.accent" -> t.getLight().getAccent();
            case "light.bgTop" -> t.getLight().getBgTop();
            case "light.bgBottom" -> t.getLight().getBgBottom();
            case "dark.accent" -> t.getDark().getAccent();
            case "dark.bgTop" -> t.getDark().getBgTop();
            case "dark.bgBottom" -> t.getDark().getBgBottom();
            case "defaultMode" -> t.getDefaultMode();
            case "radius" -> t.getRadius();
            case "card" -> t.getCard();
            case "density" -> t.getDensity();
            case "columns" -> String.valueOf(t.getColumns());
            case "maxWidth" -> String.valueOf(t.getMaxWidth());
            case "background" -> t.getBackground();
            case "font" -> t.getFont();
            case "motion" -> String.valueOf(t.isMotion());
            case "showSearch" -> String.valueOf(t.isShowSearch());
            default -> "";
        };
    }

    static String label(String field) {
        return switch (field) {
            case "light.accent" -> "浅色主色";
            case "light.bgTop" -> "浅色背景起始色";
            case "light.bgBottom" -> "浅色背景结束色";
            case "dark.accent" -> "深色主色";
            case "dark.bgTop" -> "深色背景起始色";
            case "dark.bgBottom" -> "深色背景结束色";
            case "defaultMode" -> "默认深浅";
            case "radius" -> "圆角";
            case "card" -> "卡片样式";
            case "density" -> "密度";
            case "columns" -> "宽屏列数";
            case "maxWidth" -> "最大宽度";
            case "background" -> "背景";
            case "font" -> "字体";
            case "motion" -> "动效";
            case "showSearch" -> "搜索框";
            default -> field;
        };
    }

    /** 展示文案：枚举转中文，颜色与数字原样。 */
    static String display(String field, String value) {
        if (field == null || value == null) {
            return "";
        }
        return switch (field + ":" + value) {
            case "radius:none" -> "直角";
            case "radius:sm" -> "小圆角";
            case "radius:md" -> "标准圆角";
            case "radius:lg" -> "大圆角";
            case "card:soft" -> "柔和";
            case "card:outline" -> "描边";
            case "card:solid" -> "实底";
            case "card:ghost" -> "无底";
            case "density:compact" -> "紧凑";
            case "density:normal" -> "标准";
            case "density:cozy" -> "宽松";
            case "background:gradient" -> "渐变";
            case "background:plain" -> "纯色";
            case "background:grid" -> "网格";
            case "background:dots" -> "点阵";
            case "font:system" -> "默认字体";
            case "font:serif" -> "衬线";
            case "font:round" -> "圆体";
            case "font:mono" -> "等宽";
            case "defaultMode:system" -> "跟随系统";
            case "defaultMode:light" -> "浅色";
            case "defaultMode:dark" -> "深色";
            case "columns:0" -> "自动（5 列）";
            case "columns:4" -> "4 列";
            case "columns:5" -> "5 列";
            case "columns:6" -> "6 列";
            case "maxWidth:960" -> "960px";
            case "maxWidth:1120" -> "1120px";
            case "maxWidth:1280" -> "1280px";
            case "maxWidth:1440" -> "1440px";
            case "motion:true" -> "开启";
            case "motion:false" -> "关闭";
            case "showSearch:true" -> "开启";
            case "showSearch:false" -> "关闭";
            default -> value;
        };
    }

    /* ---------------- 对比度 ---------------- */

    /** 需要自动修正一次的问题列表（任一模式主色与背景对比度低于 4.5:1）。 */
    static List<String> contrastIssues(NavConfig.Theme theme) {
        List<String> issues = new ArrayList<>();
        if (theme == null || theme.getLight() == null || theme.getDark() == null) {
            return issues;
        }
        addContrastIssue(issues, "浅色模式", theme.getLight().getAccent(), theme.getLight().getBgTop());
        addContrastIssue(issues, "深色模式", theme.getDark().getAccent(), theme.getDark().getBgTop());
        return issues;
    }

    private static void addContrastIssue(List<String> issues, String mode, String accent, String bg) {
        double ratio = contrastRatio(accent, bg);
        if (ratio < CONTRAST_TARGET) {
            issues.add(String.format(Locale.ROOT, "%s下主色 %s 与背景起始色 %s 的对比度为 %.2f:1，低于 %.1f:1",
                mode, accent, bg, ratio, CONTRAST_TARGET));
        }
    }

    static boolean needsContrastRetry(NavConfig.Theme theme) {
        return !contrastIssues(theme).isEmpty();
    }

    /** 最终结果中的对比度软提示（仍低于 3:1 用「偏低」，3:1~4.5:1 用「略低」）。 */
    static List<String> contrastWarnings(NavConfig.Theme theme) {
        List<String> out = new ArrayList<>();
        if (theme == null || theme.getLight() == null || theme.getDark() == null) {
            return out;
        }
        addContrastWarning(out, "浅色模式", theme.getLight().getAccent(), theme.getLight().getBgTop());
        addContrastWarning(out, "深色模式", theme.getDark().getAccent(), theme.getDark().getBgTop());
        return out;
    }

    private static void addContrastWarning(List<String> out, String mode, String accent, String bg) {
        double ratio = contrastRatio(accent, bg);
        if (ratio < CONTRAST_MIN) {
            out.add(String.format(Locale.ROOT,
                "%s下主色与背景的对比度偏低（%.2f:1，建议不低于 %.1f:1），链接与强调文字可能不易辨认",
                mode, ratio, CONTRAST_TARGET));
        } else if (ratio < CONTRAST_TARGET) {
            out.add(String.format(Locale.ROOT,
                "%s下主色与背景的对比度略低（%.2f:1，建议不低于 %.1f:1）",
                mode, ratio, CONTRAST_TARGET));
        }
    }

    /** WCAG 2.x 相对亮度对比度；任一颜色非法时返回 21（视为无风险）。 */
    static double contrastRatio(String a, String b) {
        if (!NavValidator.isHexColor(a) || !NavValidator.isHexColor(b)) {
            return 21.0;
        }
        double la = luminance(a);
        double lb = luminance(b);
        double hi = Math.max(la, lb);
        double lo = Math.min(la, lb);
        return (hi + 0.05) / (lo + 0.05);
    }

    private static double luminance(String hex) {
        int n = Integer.parseInt(hex.substring(1), 16);
        double r = channel((n >> 16) & 255);
        double g = channel((n >> 8) & 255);
        double b = channel(n & 255);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double channel(int v) {
        double s = v / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    /* ---------------- 输出抽取与基础工具 ---------------- */

    /** 从模型输出中取出主题对象：优先根对象；若根对象只有 theme 字段也容忍。 */
    private static Map<?, ?> outputMap(Object output) {
        if (!(output instanceof Map<?, ?> map)) {
            return null;
        }
        boolean hasKnown = false;
        for (Object key : map.keySet()) {
            if (key != null && KNOWN_FIELDS.contains(String.valueOf(key))) {
                hasKnown = true;
                break;
            }
        }
        if (!hasKnown && map.get("theme") instanceof Map<?, ?> inner) {
            return inner;
        }
        return map;
    }

    private static List<String> collectWarnings(NavAiRawResult raw) {
        List<String> warnings = new ArrayList<>();
        if (raw.warnings() != null) {
            for (String w : raw.warnings()) {
                addWarning(warnings, w);
            }
        }
        return warnings;
    }

    private static String finishReason(NavAiRawResult raw) {
        return raw.finishReason() == null || raw.finishReason().isBlank() ? "UNKNOWN" : raw.finishReason();
    }

    private static void addWarning(List<String> warnings, String warning) {
        if (warning != null && !warning.isBlank() && !warnings.contains(warning)) {
            warnings.add(warning);
        }
    }

    /** 深拷贝主题（不共享引用），未归一化。 */
    static NavConfig.Theme copy(NavConfig.Theme src) {
        return src == null ? new NavConfig.Theme() : src.copy();
    }
}
