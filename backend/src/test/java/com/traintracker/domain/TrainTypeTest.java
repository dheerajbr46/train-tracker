package com.traintracker.domain;

import org.junit.jupiter.api.Test;

import static com.traintracker.domain.TrainType.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TrainTypeTest {

    @Test
    void prefersTheMostSpecificKind() {
        assertEquals(VANDE_BHARAT_SLEEPER, TrainType.classify("Vande Bharat Sleeper", "", "20000"));
        assertEquals(RAJDHANI, TrainType.classify(null, "Mumbai Tejas Rajdhani Express", "12951"));
        assertEquals(JAN_SHATABDI, TrainType.classify(null, "Jan Shatabdi Express", "12055"));
        assertEquals(SHATABDI, TrainType.classify("Superfast Express", "New Delhi - Rani Kamlapati Shatabdi Express", "12002"));
        assertEquals(DURONTO, TrainType.classify(null, "SC DURONTO EXP", "12220"));
    }

    @Test
    void understandsTheLabelsTheSourceUses() {
        assertEquals(SUBURBAN, TrainType.classify("Mumbai Suburban EMU", "Churchgate Fast", "90001"));
        assertEquals(EXPRESS, TrainType.classify("Mail/Express", "Some Express", "17001"));
        assertEquals(MEMU, TrainType.classify("MEMU", "", "67001"));
        assertEquals(SUPERFAST, TrainType.classify("Superfast Express", "Malwa SF Express", "12919"));
        assertEquals(PASSENGER, TrainType.classify("Passenger", "", "57001"));
    }

    @Test
    void doesNotMistakePlaceNamesForTrainKinds() {
        assertEquals(EXPRESS, TrainType.classify(null, "Udaipur City Express", "19000"));
    }

    @Test
    void fallsBackToTheNumber() {
        assertEquals(SUPERFAST, TrainType.classify(null, "Godavari Express", "12727"));
        assertEquals(DEMU, TrainType.classify(null, "Kacheguda - Nizamabad", "77601"));
        assertEquals(SPECIAL, TrainType.classify(null, "Festival", "07001"));
        assertEquals(OTHER, TrainType.classify(null, null, "7-SPL"));
    }
}
