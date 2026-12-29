package com.traintracker.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class TrainApiTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void searchesTrains() throws Exception {
        mvc().perform(get("/api/trains").param("q", "Khammam"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].number").value("00001"))
                .andExpect(jsonPath("$[0].type").value("VANDE_BHARAT"));
    }

    @Test
    void listsTrainsInAnArea() throws Exception {
        mvc().perform(get("/api/trains/map?south=6&west=68&north=36&east=98"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").isNumber())
                .andExpect(jsonPath("$.trains[0].location.lat").isNumber());
    }

    @Test
    void listsOneKindOfTrainInAnArea() throws Exception {
        mvc().perform(get("/api/trains/map?south=6&west=68&north=36&east=98&type=RAJDHANI,MEMU"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trains[0].type").value("RAJDHANI"));
        mvc().perform(get("/api/trains/map?south=6&west=68&north=36&east=98&type=ROCKET"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void describesATrain() throws Exception {
        mvc().perform(get("/api/trains/00001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulated").value(true))
                .andExpect(jsonPath("$.stops[0].code").value("SC"))
                .andExpect(jsonPath("$.path[0].lat").isNumber());
    }

    @Test
    void streamsPositions() throws Exception {
        mvc().perform(get("/api/trains/00001/live"))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted());
    }

    @Test
    void rejectsUnknownTrains() throws Exception {
        mvc().perform(get("/api/trains/99999")).andExpect(status().isNotFound());
        mvc().perform(get("/api/trains/99999/live")).andExpect(status().isNotFound());
    }
}
