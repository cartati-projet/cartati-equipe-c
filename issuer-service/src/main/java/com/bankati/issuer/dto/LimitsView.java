package com.bankati.issuer.dto;

import com.bankati.issuer.domain.CardLimit;

public record LimitsView(long perTxCents, long dailyCents, long monthlyCents,
                         long perTxCeilingCents, long dailyCeilingCents, long monthlyCeilingCents) {

    public static LimitsView from(CardLimit l) {
        return new LimitsView(l.getPerTxCents(), l.getDailyCents(), l.getMonthlyCents(),
                l.getPerTxCeilingCents(), l.getDailyCeilingCents(), l.getMonthlyCeilingCents());
    }
}
