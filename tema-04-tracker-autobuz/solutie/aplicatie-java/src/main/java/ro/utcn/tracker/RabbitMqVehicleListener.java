package ro.utcn.tracker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.rabbitmq.client.BuiltinExchangeType;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.DeliverCallback;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;

public class RabbitMqVehicleListener {
    private static final String EXCHANGE_NAME = "cluj.vehicles";
    private static final double ALERT_DISTANCE_METERS = 500.0;

    public void listen(
            int selectedRouteId,
            String selectedLine,
            double stopLat,
            double stopLon
    ) throws Exception {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(requiredEnvironmentVariable("RABBITMQ_HOST"));
        factory.setPort(Integer.parseInt(
                requiredEnvironmentVariable("RABBITMQ_PORT")
        ));
        factory.setUsername(requiredEnvironmentVariable("RABBITMQ_USER"));
        factory.setPassword(requiredEnvironmentVariable("RABBITMQ_PASS"));
        factory.setAutomaticRecoveryEnabled(true);

        ObjectMapper mapper = new ObjectMapper();
        Set<String> alertedVehicles = ConcurrentHashMap.newKeySet();

        try (MqttTrackerPublisher mqtt = new MqttTrackerPublisher();
             Connection connection = factory.newConnection();
             Channel channel = connection.createChannel()) {

            channel.exchangeDeclare(
                    EXCHANGE_NAME,
                    BuiltinExchangeType.FANOUT,
                    false
            );

            String queueName =
                    channel.queueDeclare("", false, true, true, null).getQueue();

            channel.queueBind(queueName, EXCHANGE_NAME, "");

            System.out.println(
                    "Ascult pozițiile pentru linia " + selectedLine
                            + ". Așteaptă mesajele cu pozițiile autobuzelor."
            );

            DeliverCallback callback = (consumerTag, delivery) -> {
                try {
                    JsonNode vehicle = mapper.readTree(delivery.getBody());

                    int vehicleRouteId =
                            vehicle.path("route_id").asInt(-1);
                    String vehicleLine =
                            vehicle.path("line").asText("");

                    boolean matchesRoute =
                            vehicleRouteId == selectedRouteId
                                    || (vehicleRouteId < 0
                                    && vehicleLine.equals(selectedLine));

                    if (!matchesRoute) {
                        return;
                    }

                    int ageSeconds = vehicle.path("age").asInt(-1);

                    if (ageSeconds > 60) {
                        return;
                    }

                    double busLat =
                            vehicle.path("lat").asDouble(Double.NaN);
                    double busLon =
                            vehicle.path("lon").asDouble(Double.NaN);

                    if (!Double.isFinite(busLat)
                            || !Double.isFinite(busLon)) {
                        return;
                    }

                    String vehicleLabel = vehicle.path("label").asText(
                            vehicle.path("id").asText("?")
                    );

                    double distance = distanceMeters(
                            busLat,
                            busLon,
                            stopLat,
                            stopLon
                    );

                    boolean isNear = distance <= ALERT_DISTANCE_METERS;

                    System.out.printf(
                            "Autobuz %s: lat=%.6f, lon=%.6f, vechime=%s, "
                                    + "distanță până la stație=%.0f m%n",
                            vehicleLabel,
                            busLat,
                            busLon,
                            ageSeconds < 0
                                    ? "necunoscută"
                                    : ageSeconds + " s",
                            distance
                    );

                    ObjectNode payload = mapper.createObjectNode();
                    payload.put("line", selectedLine);
                    payload.put("route_id", selectedRouteId);
                    payload.put("vehicle_id", vehicleLabel);
                    payload.put("bus_lat", busLat);
                    payload.put("bus_lon", busLon);
                    payload.put("stop_lat", stopLat);
                    payload.put("stop_lon", stopLon);
                    payload.put("distance_m", Math.round(distance));
                    payload.put("near", isNear);
                    payload.put("age_s", ageSeconds);

                    mqtt.publish(payload.toString());

                    if (isNear && alertedVehicles.add(vehicleLabel)) {
                        System.out.printf(
                                "ALERTĂ: autobuzul %s se apropie de stație "
                                        + "(%.0f m).%n",
                                vehicleLabel,
                                distance
                        );
                    }
                } catch (Exception e) {
                    System.err.println(
                            "Eroare la procesarea sau trimiterea poziției: "
                                    + e.getMessage()
                    );
                }
            };

            channel.basicConsume(queueName, true, callback, consumerTag -> { });

            // Aplicația rămâne pornită cât timp ascultă pozițiile.
            new CountDownLatch(1).await();
        }
    }

    private static double distanceMeters(
            double lat1,
            double lon1,
            double lat2,
            double lon2
    ) {
        final double earthRadiusMeters = 6_371_000.0;

        double latDifference = Math.toRadians(lat2 - lat1);
        double lonDifference = Math.toRadians(lon2 - lon1);

        double a =
                Math.sin(latDifference / 2) * Math.sin(latDifference / 2)
                        + Math.cos(Math.toRadians(lat1))
                        * Math.cos(Math.toRadians(lat2))
                        * Math.sin(lonDifference / 2)
                        * Math.sin(lonDifference / 2);

        a = Math.max(0.0, Math.min(1.0, a));

        return earthRadiusMeters
                * 2
                * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
    }

    private String requiredEnvironmentVariable(String name) {
        String value = System.getenv(name);

        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Lipsește variabila de mediu " + name
            );
        }

        return value;
    }
}