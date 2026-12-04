package com.fintrack.service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Locale;

/** Income and expense totals for one calendar month. */
public record MonthlySummary(YearMonth month, BigDecimal income, BigDecimal expenses) {

    /** Short month name for chart axes, e.g. "Jan". */
    public String label() {
        return month.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
    }
}
