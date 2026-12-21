package com.tutorbase.courseware.publish;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 课件内容质量的轻量提示（不阻塞发布）。
 *
 * <p>与 {@code tutor-nest-vue/docs/文章格式规范.md} 的「内容质量校验」对齐：
 * 后端只做能确定性判断的机械检查，给 Agent 预检接口返回 {@code warnings[]} 便于一次改对。
 */
public final class CoursewareQualityChecker {

    private static final Pattern AUTO_ANSWER = Pattern.compile("【@】");
    private static final Pattern EXPLICIT_ANSWER = Pattern.compile("【@(\\d+)】");
    private static final Pattern STEM_TOKEN = Pattern.compile("【题干\\s*(\\d+)(?:\\s*-\\s*(\\d+))?\\s*】");
    private static final Pattern NEXT_TOKEN = Pattern.compile("【题干\\s*\\d+|【@\\d*】");
    private static final Pattern INDENTED_MARKER = Pattern.compile("^(?: {4,}|\\t|> {4,}).*(?:【@\\d*】|【题干\\s*\\d+)");

    private CoursewareQualityChecker() {
    }

    /** @return 逐条警告；空列表表示没有发现常见格式问题 */
    public static List<String> warnings(String markdown) {
        String source = markdown == null ? "" : markdown;
        List<String> warnings = new ArrayList<>();

        boolean hasAuto = AUTO_ANSWER.matcher(source).find();
        boolean hasExplicit = EXPLICIT_ANSWER.matcher(source).find();
        if (hasAuto && hasExplicit) {
            warnings.add("混用了旧写法【@】和新写法【@N】，请全部改成带编号的【@N】");
        }

        TreeSet<Integer> ids = new TreeSet<>();
        for (Matcher matcher = EXPLICIT_ANSWER.matcher(source); matcher.find(); ) {
            try {
                ids.add(Integer.parseInt(matcher.group(1)));
            } catch (NumberFormatException ignored) {
                // 超长编号交给发布校验，这里只做缺号提示
            }
        }
        List<Integer> missing = new ArrayList<>();
        if (ids.isEmpty()) {
            List<String> autoIds = CoursewareValidator.answerIds(source);
            int max = 0;
            for (String id : autoIds) {
                try {
                    max = Math.max(max, Integer.parseInt(id));
                } catch (NumberFormatException ignored) {
                    // 非数字题号忽略
                }
            }
            for (int id = 1; id <= max; id++) {
                if (!autoIds.contains(Integer.toString(id))) {
                    missing.add(id);
                }
            }
        } else {
            int max = ids.last();
            for (int id = 1; id <= max; id++) {
                if (!ids.contains(id)) {
                    missing.add(id);
                }
            }
        }
        if (!missing.isEmpty()) {
            warnings.add("题号不连续，缺少：" + missing.stream().map(String::valueOf)
                    .collect(java.util.stream.Collectors.joining("、"))
                    + "；新课件建议从 1 开始连续编号");
        }

        String[] lines = source.split("\n", -1);
        for (int index = 0; index < lines.length; index++) {
            if (INDENTED_MARKER.matcher(lines[index]).matches()) {
                warnings.add("第 " + (index + 1) + " 行的题干/作答标记被缩进，可能被渲染成代码块，请顶格书写");
            }
        }

        for (Matcher matcher = STEM_TOKEN.matcher(source); matcher.find(); ) {
            int end = source.length();
            Matcher next = NEXT_TOKEN.matcher(source);
            next.region(matcher.end(), source.length());
            if (next.find()) {
                end = next.start();
            }
            String fragment = source.substring(matcher.end(), end);
            int separator = fragment.indexOf("\n---");
            if (separator >= 0) {
                fragment = fragment.substring(0, separator);
            }
            String plain = fragment.replaceAll("(?m)^\\s*>\\s?", "")
                    .replace("**", "")
                    .replace("`", "")
                    .replaceAll("\\s+", "");
            if (plain.length() < 5) {
                String label = matcher.group(2) == null
                        ? matcher.group(1)
                        : matcher.group(1) + "-" + matcher.group(2);
                warnings.add("第 " + label + " 题题干少于 5 个字符，错题本里可能看不清");
            }
        }
        return warnings;
    }
}