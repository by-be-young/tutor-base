package com.tutorbase.learning;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AnswerGradingPolicyTest {

    @Test
    void acceptsEquivalentWindowsAndUnixLineEndings() {
        assertThat(AnswerGradingPolicy.grade("first\r\nsecond", "first\nsecond")).isEqualTo("correct");
        assertThat(AnswerGradingPolicy.grade("first\rsecond", "first\nsecond")).isEqualTo("correct");
    }

    @Test
    void acceptsSingleChoiceAnswersIgnoringCaseWidthAndWhitespace() {
        assertThat(AnswerGradingPolicy.grade("b", "B")).isEqualTo("correct");
        assertThat(AnswerGradingPolicy.grade(" B ", "B")).isEqualTo("correct");
        assertThat(AnswerGradingPolicy.grade("Ｂ", "B")).isEqualTo("correct");
        assertThat(AnswerGradingPolicy.grade("\u3000b\n", "B")).isEqualTo("correct");
    }

    @Test
    void acceptsWordAnswersIgnoringCaseAndExtraWhitespace() {
        assertThat(AnswerGradingPolicy.grade("To  Revolutionize", "to revolutionize")).isEqualTo("correct");
        assertThat(AnswerGradingPolicy.grade("  to revolutionize  ", "to revolutionize")).isEqualTo("correct");
        assertThat(AnswerGradingPolicy.grade("to\trevolutionize", "to revolutionize")).isEqualTo("correct");
    }

    @Test
    void keepsDifferentAnswerContentSignificant() {
        assertThat(AnswerGradingPolicy.grade("42", "41")).isEqualTo("wrong");
        assertThat(AnswerGradingPolicy.grade("B", "C")).isEqualTo("wrong");
        assertThat(AnswerGradingPolicy.grade("B", "BC")).isEqualTo("wrong");
        assertThat(AnswerGradingPolicy.grade("first\nsecond", "first second")).isEqualTo("wrong");
    }
}