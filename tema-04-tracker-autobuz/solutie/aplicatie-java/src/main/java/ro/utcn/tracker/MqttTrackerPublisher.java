package ro.utcn.tracker;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public class MqttTrackerPublisher implements AutoCloseable {
    private static final String DEFAULT_BROKER_URI =
            "tcp://control.aut.utcluj.ro:11188";

    private static final String DEFAULT_TOPIC =
            "costin-denisa/tema4/tracker";

    private final MqttClient client;
    private final String topic;

    public MqttTrackerPublisher() throws MqttException {
        String brokerUri = getEnvironmentVariableOrDefault(
                "MQTT_BROKER_URI",
                DEFAULT_BROKER_URI
        );

        topic = getEnvironmentVariableOrDefault(
                "MQTT_TOPIC",
                DEFAULT_TOPIC
        );

        String clientId = "tracker-java-" + UUID.randomUUID();

        client = new MqttClient(
                brokerUri,
                clientId,
                new MemoryPersistence()
        );

        MqttConnectOptions options = new MqttConnectOptions();
        options.setCleanSession(true);
        options.setAutomaticReconnect(true);

        client.connect(options);

        System.out.println("Conectat la MQTT: " + brokerUri);
        System.out.println("Public pe topicul: " + topic);
    }

    public void publish(String payload) throws MqttException {
        MqttMessage message = new MqttMessage(
                payload.getBytes(StandardCharsets.UTF_8)
        );

        message.setQos(0);
        message.setRetained(false);

        client.publish(topic, message);
    }

    private static String getEnvironmentVariableOrDefault(
            String name,
            String defaultValue
    ) {
        String value = System.getenv(name);

        if (value == null || value.isBlank()) {
            return defaultValue;
        }

        return value;
    }

    @Override
    public void close() throws MqttException {
        if (client.isConnected()) {
            client.disconnect();
        }

        client.close();
    }
}