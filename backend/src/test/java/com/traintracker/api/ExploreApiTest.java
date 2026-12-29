package com.traintracker.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class ExploreApiTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void summarisesTheCountry() throws Exception {
        mvc().perform(get("/api/explore/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").isNumber())
                .andExpect(jsonPath("$.types[0].type").value("VANDE_BHARAT_SLEEPER"));
    }

    @Test
    void listsTrainsByKind() throws Exception {
        mvc().perform(get("/api/explore/trains?type=SUPERFAST,EXPRESS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trains[0].type").value("SUPERFAST"))
                .andExpect(jsonPath("$.trains[0].fromRupees").isNumber());
        mvc().perform(get("/api/explore/trains?page=-1")).andExpect(status().isOk());
    }

    @Test
    void listsDisruptionsAndTheReplay() throws Exception {
        mvc().perform(get("/api/explore/disruptions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kind").value("CANCELLED"))
                .andExpect(jsonPath("$[0].startDate").isString());
        mvc().perform(get("/api/explore/replay"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.frames[0].positions[1]").isNumber());
    }

    @Test
    void showsAStationAndTheTrainsFromIt() throws Exception {
        mvc().perform(get("/api/stations?q=waran"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("WL"));
        mvc().perform(get("/api/stations/WL/board"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.station.name").value("Warangal"))
                .andExpect(jsonPath("$.trains[0].status").isString());
        mvc().perform(get("/api/stations/NOWHERE/board")).andExpect(status().isNotFound());
        mvc().perform(get("/api/stations/WL/trains-to/BZA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trains[0].departure").isNumber());
    }

    @Test
    void saysHowLateATrainUsuallyIs() throws Exception {
        mvc().perform(get("/api/trains/00001/usual-delays"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stations[0].code").value("SC"));
        mvc().perform(get("/api/trains/00001/incoming")).andExpect(status().isNotFound());
    }

    @Test
    void estimatesFaresButHasNoExactOnesForDemoTrains() throws Exception {
        mvc().perform(get("/api/explore/fares/00001?from=SC&to=BZA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("CC"))
                .andExpect(jsonPath("$[0].rupees").isNumber());
        mvc().perform(get("/api/explore/fares/00001?from=BZA&to=SC")).andExpect(status().isNotFound());
        mvc().perform(get("/api/explore/fares/00001/CC?from=SC&to=BZA")).andExpect(status().isNotFound());
        mvc().perform(get("/api/explore/fares/00001/XX?from=SC&to=BZA")).andExpect(status().isNotFound());
    }
}
