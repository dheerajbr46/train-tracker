package com.traintracker.domain;

/** Ways to travel, cheapest first, with the codes printed on Indian tickets. */
public enum TravelClass {
    GN("General, no reservation"),
    S2("2S", "Second sitting"),
    SL("Sleeper"),
    CC("AC chair car"),
    A3E("3E", "AC 3 tier economy"),
    A3("3A", "AC 3 tier"),
    A2("2A", "AC 2 tier"),
    EC("Executive chair car"),
    A1("1A", "AC first class");

    private final String code;
    private final String label;

    TravelClass(String label) {
        this.code = name();
        this.label = label;
    }

    TravelClass(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    public static TravelClass ofCode(String code) {
        for (TravelClass travelClass : values()) {
            if (travelClass.code.equals(code)) {
                return travelClass;
            }
        }
        throw new IllegalArgumentException("No such class: " + code);
    }
}
