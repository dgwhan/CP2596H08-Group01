package com.example.logistics.common.util;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InputLimitsTest {
    private static final Pattern INPUT = Pattern.compile("<input\\b(?:\"[^\"]*\"|[^>\"])*>");

    /** input-limits.js đọc giới hạn từ thuộc tính, thiếu max thì gõ bao nhiêu chữ số cũng được. */
    @Test
    void everyNumberInputHasMinAndMaxAndEveryPhoneOnlyTakesDigits() throws IOException {
        List<String> missing = new ArrayList<>();
        int numbers = 0;
        try (Stream<Path> files = Files.walk(Path.of("src/main/resources/templates"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".html")).toList()) {
                Matcher m = INPUT.matcher(Files.readString(file));
                while (m.find()) {
                    String tag = m.group();
                    boolean number = tag.contains("type=\"number\"");
                    if (number) numbers++;
                    if (number && !(tag.matches("(?s).*\\bmin=\".*") && tag.matches("(?s).*\\bmax=\".*"))
                            || tag.matches("(?s).*\\bname=\"(phone|contactPhone)\".*") && !tag.contains("data-allow=\"0-9\"")) {
                        missing.add(file.getFileName() + ": " + tag);
                    }
                }
            }
        }
        assertThat(numbers).isGreaterThan(20);
        assertThat(missing).isEmpty();
    }

    @Test
    void numberMustFitItsColumn() {
        assertThat(Forms.number(new BigDecimal("99999.990"), 5, 2, "Payload")).isEqualByComparingTo("99999.99");
        assertThatThrownBy(() -> Forms.number(new BigDecimal("100000"), 5, 2, "Payload")).hasMessageContaining("5 digits");
        assertThatThrownBy(() -> Forms.number(new BigDecimal("1E+20"), 12, 2, "Price")).hasMessageContaining("12 digits");
        assertThatThrownBy(() -> Forms.number(new BigDecimal("-1.005"), 12, 2, "Price")).hasMessageContaining("2 decimals");
        assertThatThrownBy(() -> Forms.number(null, 5, 2, "Payload")).hasMessageContaining("required");
    }
}
