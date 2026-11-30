package ro.utcn.tracker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        String apiKey = System.getenv("CTP_API_KEY");

        if (apiKey == null || apiKey.isBlank()) {
            System.err.println("Lipsește variabila de mediu CTP_API_KEY.");
            return;
        }

        CtpApiClient api = new CtpApiClient(apiKey);
        ObjectMapper mapper = new ObjectMapper();

        JsonNode lines = mapper.readTree(api.getLines()).path("lines");

        if (!lines.isArray() || lines.isEmpty()) {
            System.out.println("API-ul nu a returnat nicio linie.");
            return;
        }

        try (Scanner scanner = new Scanner(System.in)) {
            System.out.println("Linii disponibile:");

            for (int i = 0; i < lines.size(); i++) {
                JsonNode line = lines.get(i);

                System.out.printf(
                        "%d. Linia %s — %s (route_id: %s)%n",
                        i + 1,
                        line.path("line").asText("?"),
                        line.path("name").asText("nume indisponibil"),
                        line.path("route_id").asText("?")
                );
            }

            int lineChoice = readChoice(scanner, lines.size(), "Alege linia: ");
            JsonNode selectedLine = lines.get(lineChoice - 1);
            int routeId = selectedLine.path("route_id").asInt(-1);

            if (routeId < 0) {
                System.out.println("Linia selectată nu are un route_id valid.");
                return;
            }

            JsonNode directions =
                    mapper.readTree(api.getRoute(routeId)).path("directions");

            if (!directions.isArray() || directions.isEmpty()) {
                System.out.println("Nu am găsit sensurile sau stațiile acestei linii.");
                return;
            }

            System.out.println(
                    "\nSensuri disponibile pentru linia "
                            + selectedLine.path("line").asText("?") + ":"
            );

            for (int i = 0; i < directions.size(); i++) {
                JsonNode direction = directions.get(i);

                System.out.printf(
                        "%d. %s%n",
                        i + 1,
                        direction.path("headsign").asText("sens necunoscut")
                );
            }

            int directionChoice =
                    readChoice(scanner, directions.size(), "Alege sensul: ");

            JsonNode stops =
                    directions.get(directionChoice - 1).path("stops");

            if (!stops.isArray() || stops.isEmpty()) {
                System.out.println("Nu am găsit stații pentru acest sens.");
                return;
            }

            System.out.println("\nStații disponibile:");

            for (int i = 0; i < stops.size(); i++) {
                JsonNode stop = stops.get(i);

                System.out.printf(
                        "%d. %s%n",
                        i + 1,
                        stop.path("name").asText("stație fără nume")
                );
            }

            int stopChoice = readChoice(scanner, stops.size(), "Alege stația: ");
            JsonNode selectedStop = stops.get(stopChoice - 1);

            double stopLat = selectedStop.path("lat").asDouble(Double.NaN);
            double stopLon = selectedStop.path("lon").asDouble(Double.NaN);

            if (!Double.isFinite(stopLat) || !Double.isFinite(stopLon)) {
                System.out.println("Stația selectată nu are coordonate valide.");
                return;
            }

            String lineName = selectedLine.path("line").asText("?");

            System.out.println("\nSelecția ta:");
            System.out.println("Linie: " + lineName);
            System.out.println(
                    "Stație: " + selectedStop.path("name").asText("?")
            );
            System.out.printf(
                    "Coordonate: lat=%.6f, lon=%.6f%n",
                    stopLat,
                    stopLon
            );

            System.out.println("\nAștept poziția autobuzului...");

            new RabbitMqVehicleListener().listen(
                    routeId,
                    lineName,
                    stopLat,
                    stopLon
            );
        }
    }

    private static int readChoice(Scanner scanner, int max, String prompt) {
        while (true) {
            System.out.print(prompt);
            String input = scanner.nextLine().trim();

            try {
                int choice = Integer.parseInt(input);

                if (choice >= 1 && choice <= max) {
                    return choice;
                }
            } catch (NumberFormatException ignored) {
                // Cerem din nou o alegere validă.
            }

            System.out.println("Introdu un număr între 1 și " + max + ".");
        }
    }
}