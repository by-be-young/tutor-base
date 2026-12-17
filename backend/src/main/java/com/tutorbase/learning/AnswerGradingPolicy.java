package com.tutorbase.learning;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

final class AnswerGradingPolicy {

    private AnswerGradingPolicy() {
    }

    static String grade(String submittedAnswer, String referenceAnswer) {
        return normalize(submittedAnswer).equals(normalize(referenceAnswer)) ? "correct" : "wrong";
    }

    /**
     * 自动批阅比较前的归一化：统一换行、全半角、大小写与空白差异。
     * 单选题的 "b"、" B "、"Ｂ" 与标准答案 "B" 视为一致；
     * 多词答案忽略首尾空白并把连续空白合并为一个空格。
     */
    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String text = Normalizer.normalize(value, Normalizer.Form.NFKC)
                .replace("\r\n", "\n")
                .replace('\r', '\n');
        return Arrays.stream(text.split("\n", -1))
                .map(line -> line.strip().replaceAll("\\s+", " "))
                .filter(line -> !line.isEmpty())
                .collect(Collectors.joining("\n"))
                .toLowerCase(Locale.ROOT);
    }
}