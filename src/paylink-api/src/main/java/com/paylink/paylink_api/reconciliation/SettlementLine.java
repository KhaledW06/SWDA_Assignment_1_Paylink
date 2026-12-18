package com.paylink.paylink_api.reconciliation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** One row of a biller's settlement file: reference,amount,status. */
public record SettlementLine(String reference, BigDecimal amount, String status) {

    /** Parses the CSV the billers send (header line first). Blank lines are skipped. */
    public static List<SettlementLine> parseCsv(String csv) {
        List<SettlementLine> lines = new ArrayList<>();
        String[] rows = csv.strip().split("\\R");
        for (int i = 1; i < rows.length; i++) {
            String row = rows[i].strip();
            if (row.isEmpty()) {
                continue;
            }
            String[] cols = row.split(",");
            if (cols.length < 3) {
                throw new IllegalArgumentException("Settlement line " + (i + 1) + " needs reference,amount,status");
            }
            lines.add(new SettlementLine(cols[0].strip(), new BigDecimal(cols[1].strip()), cols[2].strip()));
        }
        return lines;
    }
}
