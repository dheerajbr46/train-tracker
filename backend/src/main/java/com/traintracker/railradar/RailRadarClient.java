package com.traintracker.railradar;

import com.traintracker.tracking.DataSourceException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Calls RailRadar over HTTP. The key stays on the server and is sent as a header, never in a URL. */
public final class RailRadarClient implements RailRadarApi {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    private final RestClient http;

    public RailRadarClient(String baseUrl, String apiKey) {
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        requests.setReadTimeout(READ_TIMEOUT);
        this.http = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requests)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();
    }

    @Override
    public List<DirectoryItem> directory() {
        return get(new ParameterizedTypeReference<>() { }, "/v1/lookup/trains/filter");
    }

    @Override
    public Map<String, String> trainNames() {
        return get(new ParameterizedTypeReference<>() { }, "/v1/lookup/trains");
    }

    @Override
    public Details details(String number) {
        return get(new ParameterizedTypeReference<>() { }, "/v1/trains/{number}?haltsOnly=true", number);
    }

    @Override
    public RouteLine route(String number) {
        return get(new ParameterizedTypeReference<>() { }, "/v1/trains/{number}/route?format=geojson", number);
    }

    @Override
    public Live live(String number, LocalDate date) {
        return date == null
                ? get(new ParameterizedTypeReference<>() { }, "/v1/trains/{number}/live?haltsOnly=true", number)
                : get(new ParameterizedTypeReference<>() { }, "/v1/trains/{number}/live?haltsOnly=true&date={date}", number, date);
    }

    @Override
    public List<MapItem> runningTrains() {
        return get(new ParameterizedTypeReference<>() { }, "/v1/legacy/trains/live-map");
    }

    @Override
    public Exceptions exceptions() {
        return get(new ParameterizedTypeReference<>() { }, "/v1/trains/exceptions");
    }

    @Override
    public Map<String, String> stations() {
        return get(new ParameterizedTypeReference<>() { }, "/v1/lookup/stations");
    }

    @Override
    public Board board(String station) {
        return get(new ParameterizedTypeReference<>() { }, "/v1/stations/{code}/live?hours=4", station);
    }

    @Override
    public Between between(String from, String to, LocalDate date) {
        return get(new ParameterizedTypeReference<>() { }, "/v1/trains/between/{from}/{to}?live=true&date={date}",
                from, to, date);
    }

    @Override
    public DelayReport delays(String number) {
        return get(new ParameterizedTypeReference<>() { }, "/v1/trains/{number}/delay", number);
    }

    @Override
    public Fare fare(String number, String from, String to, String classCode, LocalDate date) {
        return get(new ParameterizedTypeReference<>() { },
                "/v1/trains/{number}/fare?source={from}&destination={to}&classCode={class}&journeyDate={date}",
                number, from, to, classCode, date);
    }

    private <T> T get(ParameterizedTypeReference<Envelope<T>> type, String path, Object... variables) {
        try {
            Envelope<T> envelope = http.get().uri(path, variables).retrieve().body(type);
            if (envelope == null || envelope.data() == null) {
                throw new DataSourceException("RailRadar sent an empty answer for " + path, null);
            }
            return envelope.data();
        } catch (RestClientException e) {
            throw new DataSourceException("RailRadar request failed: " + path, e);
        }
    }

    record Envelope<T>(T data) {
    }
}
