package com.traintracker.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The kinds of passenger train people recognise. Each has its own icon in the frontend.
 *
 * <p>Order matters: when a name mentions two kinds, the first match wins, so "Tejas Rajdhani" is a
 * Rajdhani and "Jan Shatabdi" is not a Shatabdi.
 */
public enum TrainType {
    VANDE_BHARAT_SLEEPER("vande bharat.*sleeper"),
    VANDE_BHARAT("vande ?bharat"),
    AMRIT_BHARAT("amrit ?bharat"),
    NAMO_BHARAT("namo ?bharat|vande metro"),
    GATIMAAN("gatima?an"),
    RAJDHANI("rajdhani|rjdhni"),
    TEJAS("tejas"),
    JAN_SHATABDI("jan ?shatabdi|jan ?shtbdi"),
    SHATABDI("shatabdi|shtbdi"),
    DURONTO("duronto|duranto|drnto"),
    HUMSAFAR("humsafar"),
    GARIB_RATH("garib ?rath"),
    SAMPARK_KRANTI("sampark|smprk"),
    ANTYODAYA("antyodaya"),
    UDAY("uday"),
    DOUBLE_DECKER("double ?decker"),
    MAHAMANA("mahamana"),
    TOURIST("bharat gaurav|tourist|palace on wheels|maharajas|golden chariot|deccan odyssey|luxury"),
    HERITAGE("heritage|toy train|mountain railway"),

    // General service classes. These only count when nothing more specific matched.
    INTERCITY("inter ?city"),
    MEMU("memu"),
    DEMU("demu|dmu"),
    SUBURBAN("suburban|emu|mmts|local"),
    PASSENGER("passenger|pass"),
    SPECIAL("special|spl"),
    SUPERFAST("superfast|super fast|sf"),
    EXPRESS("express|exp|mail"),
    OTHER("(?!)");

    private final Pattern pattern;

    TrainType(String words) {
        this.pattern = Pattern.compile("\\b(?:" + words + ")\\b");
    }

    /**
     * Best guess from whatever a data source provides.
     *
     * @param sourceType the source's own type label, or null
     */
    public static TrainType classify(String sourceType, String name, String number) {
        String label = normalise(sourceType);
        String title = normalise(name);
        TrainType fromLabel = match(label);
        if (fromLabel.isSpecific()) {
            return fromLabel;
        }
        TrainType fromName = match(title);
        if (fromName.isSpecific()) {
            return fromName;
        }
        if (fromLabel != OTHER) {
            return fromLabel;
        }
        // "Express" in a name says little, because superfast trains use it too. The number says more.
        TrainType fromNumber = fromNumber(number);
        return fromName == OTHER || fromName == EXPRESS && fromNumber != OTHER ? fromNumber : fromName;
    }

    private boolean isSpecific() {
        return ordinal() < INTERCITY.ordinal();
    }

    private static TrainType match(String text) {
        for (TrainType type : values()) {
            if (type.pattern.matcher(text).find()) {
                return type;
            }
        }
        return OTHER;
    }

    /** Indian Railways encodes the class of service in the first digits of a five-digit number. */
    private static TrainType fromNumber(String number) {
        if (number == null || !number.matches("\\d{5}")) {
            return OTHER;
        }
        if (number.startsWith("12") || number.startsWith("20") || number.startsWith("22")) {
            return SUPERFAST;
        }
        return switch (number.charAt(0)) {
            case '0' -> SPECIAL;
            case '1', '2' -> EXPRESS;
            case '3', '4', '9' -> SUBURBAN;
            case '5' -> PASSENGER;
            case '6' -> MEMU;
            case '7' -> DEMU;
            default -> OTHER;
        };
    }

    private static String normalise(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").strip();
    }
}
