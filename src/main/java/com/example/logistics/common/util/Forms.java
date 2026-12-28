package com.example.logistics.common.util;

import com.example.logistics.common.exception.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;

public final class Forms {
    private Forms() {}

    public static String required(String value, int max, String label) {
        if(value == null || value.isBlank()) throw new IllegalArgumentException(label + " is required.");
        String v = value.trim();
        if(v.length() > max) throw new IllegalArgumentException(label + " is too long.");
        return v;
    }

    public static String phone(String value) {
        String v = required(value, 20, "Phone");
        if(!v.matches("0\\d{9,10}")) throw new IllegalArgumentException("Phone must be 10-11 digits starting with 0.");
        return v;
    }

    public static String email(String value) {
        String v = required(value, 150, "Email").toLowerCase();
        if(!v.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) throw new IllegalArgumentException("Email is not valid");
        return v;
    }

    /** Số vừa cột trong DB: tối đa {@code wholeDigits} chữ số nguyên và {@code decimals} chữ số thập phân. */
    public static BigDecimal number(BigDecimal value, int wholeDigits, int decimals, String label) {
        if (value == null) throw new IllegalArgumentException(label + " is required.");
        BigDecimal v = value.stripTrailingZeros();
        if (v.scale() > decimals) {
            throw new IllegalArgumentException(label + (decimals == 0 ? " must be a whole number."
                    : " can have at most " + decimals + " decimals."));
        }
        if (v.precision() - v.scale() > wholeDigits) {
            throw new IllegalArgumentException(label + " can have at most " + wholeDigits + " digits before the decimal point.");
        }
        return value;
    }

    public static String submit(RedirectAttributes ra, String back, Runnable action) {
        try {
            action.run();
            ra.addFlashAttribute("ok", "Saved.");
        } catch (IllegalArgumentException | IllegalStateException | ApiException e) {
            ra.addFlashAttribute("error", e.getMessage());
        } catch (DataIntegrityViolationException e) {
            ra.addFlashAttribute("error", "This value is already in use");
        }
        return "redirect:" + back;
    }
}
