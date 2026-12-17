package com.apparel.erp.common.sequence;

public enum DocumentSequenceType {
    PO("PO"),
    PAY("PAY"),
    PR("PR"),
    ADJ("ADJ"),
    EXP("EXP"),
    SR("SR");

    private final String prefix;

    DocumentSequenceType(String prefix) {
        this.prefix = prefix;
    }

    public String getPrefix() {
        return prefix;
    }
}
