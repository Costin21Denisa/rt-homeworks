package ro.utcn.tracker;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public class CtpApiClient {
    private static final String BASE_URL =
            "https://control.aut.utcluj.ro/publictransport/api";

    private final HttpClient httpClient;
    private final String apiKey;

    public CtpApiClient(String apiKey) {
        this.apiKey = apiKey;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public String getLines() throws IOException, InterruptedException {
        return get("/lines");
    }

    public String getRoute(int routeId) throws IOException, InterruptedException {
        return get("/line?route_id=" + routeId);
    }

    private String get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .timeout(Duration.ofSeconds(20))
                .header("X-API-Key", apiKey)
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("API CTP a răspuns cu HTTP "
                    + response.statusCode() + ": " + response.body());
        }

        return response.body();
    }
}