package com.traintracker.api;

import com.traintracker.trips.TripService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class TripApiTest {

    private static final String KEY = "X-Traveller-Key";

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private TripService trips;

    private final String me = UUID.randomUUID().toString();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void savesListsAndDeletesATrip() throws Exception {
        mvc.perform(get("/api/trips/departures?train=00001&from=WL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].runStart").isNumber());

        long run = trips.departures("00001", "WL").get(3).runStart().toEpochMilli();
        mvc.perform(newTrip(me, run, "WL", "KMT"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.boarding.name").value("Warangal"))
                .andExpect(jsonPath("$.stage").value("UPCOMING"));

        mvc.perform(get("/api/trips").header(KEY, me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trips.length()").value(1));
        mvc.perform(get("/api/trips").header(KEY, UUID.randomUUID().toString()))
                .andExpect(jsonPath("$.trips.length()").value(0));

        String id = trips.trips(TravellerKey.hash(me)).getFirst().trip().id().toString();
        mvc.perform(delete("/api/trips/" + id).header(KEY, UUID.randomUUID().toString())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/trips/" + id).header(KEY, me)).andExpect(status().isNoContent());
    }

    @Test
    void sharesATripThroughASecretLink() throws Exception {
        long run = trips.departures("00001", "WL").get(3).runStart().toEpochMilli();
        mvc.perform(newTrip(me, run, "WL", "KMT")).andExpect(status().isCreated());
        String id = trips.trips(TravellerKey.hash(me)).getFirst().trip().id().toString();

        mvc.perform(put("/api/trips/" + id + "/share").header(KEY, UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/trips/" + id + "/share").header(KEY, me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value(TravellerKey.shareToken(me, UUID.fromString(id))));
        String link = "/api/trips/shared/" + TravellerKey.shareToken(me, UUID.fromString(id));
        mvc.perform(get(link)).andExpect(status().isOk()).andExpect(jsonPath("$.trips[0].destination.code").value("KMT"));
        mvc.perform(delete("/api/trips/" + id + "/share").header(KEY, me)).andExpect(status().isNoContent());
        mvc.perform(get(link)).andExpect(status().isNotFound());
    }

    @Test
    void changesTheReminder() throws Exception {
        long run = trips.departures("00001", "WL").get(3).runStart().toEpochMilli();
        mvc.perform(newTrip(me, run, "WL", "KMT")).andExpect(jsonPath("$.leaveMinutes").value(60));
        String reminder = "/api/trips/" + trips.trips(TravellerKey.hash(me)).getFirst().trip().id() + "/reminder";

        mvc.perform(put(reminder).header(KEY, me).contentType(MediaType.APPLICATION_JSON).content("{\"minutes\": null}"))
                .andExpect(status().isNoContent());
        mvc.perform(put(reminder).header(KEY, me).contentType(MediaType.APPLICATION_JSON).content("{\"minutes\": 9999}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void acceptsAlertsOnlyForRealBrowsers() throws Exception {
        mvc.perform(get("/api/push/key")).andExpect(status().isOk()).andExpect(jsonPath("$.publicKey").isString());
        String key = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
        String subscription = "{\"endpoint\": \"%s\", \"publicKey\": \"" + key + "\", \"auth\": \"BTBZMqHH6r4Tts7J_aSIgg\"}";
        mvc.perform(put("/api/push/subscription").header(KEY, me).contentType(MediaType.APPLICATION_JSON)
                .content(subscription.formatted("https://fcm.googleapis.com/fcm/send/" + me))).andExpect(status().isNoContent());
        mvc.perform(put("/api/push/subscription").header(KEY, me).contentType(MediaType.APPLICATION_JSON)
                .content(subscription.formatted("https://localhost/admin"))).andExpect(status().isBadRequest());
        mvc.perform(put("/api/push/subscription").header(KEY, "short").contentType(MediaType.APPLICATION_JSON)
                .content(subscription.formatted("https://fcm.googleapis.com/x"))).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/push/subscription").contentType(MediaType.APPLICATION_JSON)
                .content("{\"endpoint\": \"https://fcm.googleapis.com/fcm/send/" + me + "\"}")).andExpect(status().isNoContent());
    }

    @Test
    void explainsWhyATripIsRefused() throws Exception {
        long run = trips.departures("00001", "WL").getFirst().runStart().toEpochMilli();
        mvc.perform(newTrip(me, run, "KMT", "WL"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Choose a destination after your boarding station"));
        mvc.perform(get("/api/trips").header(KEY, "too short")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/trips")).andExpect(status().isBadRequest());
    }

    private static MockHttpServletRequestBuilder newTrip(String key, long run, String from, String to) {
        return post("/api/trips").header(KEY, key).contentType(MediaType.APPLICATION_JSON).content("""
                {"trainNumber": "00001", "runStart": %d, "boarding": "%s", "destination": "%s"}""".formatted(run, from, to));
    }
}
