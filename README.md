# AWS IoT Device SDK for Java v2 - Sample Applications

This project contains sample applications migrated from the [AWS IoT Device SDK for Java v1][v1-sdk]
to the [AWS IoT Device SDK for Java v2][v2-sdk].

The v2 SDK is built on the [AWS Common Runtime (CRT)][aws-crt-java] and supports
MQTT 3.1.1, MQTT 5, Device Shadows, Jobs, Fleet Provisioning, and more.

> **Note:** The v1 SDK (`com.amazonaws:aws-iot-device-sdk-java`) is in maintenance mode
> and will not receive new features. All new development should use the v2 SDK.

* [Overview](#overview)
* [Install the SDK](#install-the-sdk)
* [Use the SDK](#use-the-sdk)
* [Sample Applications](#sample-applications)
* [Migration from v1](#migration-from-v1)
* [API Documentation](#api-documentation)
* [License](#license)

## Overview

The AWS IoT Device SDK for Java v2 provides Java APIs for devices to connect to
AWS IoT Core using MQTT. Key features include:

* **MQTT 3.1.1 and MQTT 5** protocol support
* **X.509 certificate-based mutual TLS** authentication (port 8883)
* **WebSocket with AWS SigV4** authentication (port 443)
* **Device Shadows** - synchronize device state with the cloud
* **Jobs** - manage remote operations on devices
* **Fleet Provisioning** - provision devices at scale
* Automatic reconnection with exponential backoff
* Built on AWS Common Runtime for high performance

### Minimum Requirements

* Java 8+
* Maven 3.5+

## Install the SDK

### Maven Dependency

Add the following dependency to your project's `pom.xml`:

```xml
<dependency>
  <groupId>software.amazon.awssdk.iotdevicesdk</groupId>
  <artifactId>aws-iot-device-sdk</artifactId>
  <version>1.21.0</version>
</dependency>
```

### Build Samples from Source

```sh
$ git clone <this-repository>
$ cd aws-iot-device-sdk-java
$ mvn clean install -Dgpg.skip=true
```

## Use the SDK

### Initialize an MQTT Connection

The v2 SDK uses builder classes to construct connections.

* **MQTT over TLS 1.2** (X.509 certificate-based):

```java
import software.amazon.awssdk.crt.mqtt.MqttClientConnection;
import software.amazon.awssdk.iot.AwsIotMqttConnectionBuilder;

String endpoint = "<prefix>.iot.<region>.amazonaws.com";
String certPath = "<certificate.pem.crt>";
String keyPath = "<private.pem.key>";
String clientId = "<unique client id>";

try (AwsIotMqttConnectionBuilder builder =
        AwsIotMqttConnectionBuilder.newMtlsBuilderFromPath(certPath, keyPath)) {
    builder.withEndpoint(endpoint)
           .withClientId(clientId)
           .withCleanSession(true);
    MqttClientConnection connection = builder.build();
    connection.connect().get();
}
```

* **MQTT over WebSocket** (IAM credentials):

```java
try (AwsIotMqttConnectionBuilder builder =
        AwsIotMqttConnectionBuilder.newDefaultBuilder()) {
    builder.withEndpoint(endpoint)
           .withClientId(clientId)
           .withWebsockets(true)
           .withWebsocketSigningRegion("us-east-1")
           .withCleanSession(true);
    MqttClientConnection connection = builder.build();
    connection.connect().get();
}
```

### Publish and Subscribe

```java
import software.amazon.awssdk.crt.mqtt.MqttMessage;
import software.amazon.awssdk.crt.mqtt.QualityOfService;

// Subscribe
connection.subscribe("my/topic", QualityOfService.AT_LEAST_ONCE, (message) -> {
    String payload = new String(message.getPayload(), StandardCharsets.UTF_8);
    System.out.println("Received: " + payload);
}).get();

// Publish (blocking)
MqttMessage msg = new MqttMessage("my/topic",
    "hello".getBytes(StandardCharsets.UTF_8),
    QualityOfService.AT_LEAST_ONCE, false);
connection.publish(msg).get();

// Disconnect
connection.disconnect().get();
```

### Device Shadows

The v2 SDK provides `IotShadowClient` for shadow operations:

```java
import software.amazon.awssdk.iot.iotshadow.IotShadowClient;
import software.amazon.awssdk.iot.iotshadow.model.*;

IotShadowClient shadowClient = new IotShadowClient(connection);

// Subscribe to update accepted
UpdateShadowSubscriptionRequest subReq = new UpdateShadowSubscriptionRequest();
subReq.thingName = "myThing";
shadowClient.SubscribeToUpdateShadowAccepted(subReq,
    QualityOfService.AT_LEAST_ONCE,
    response -> System.out.println("Updated, version: " + response.version),
    error -> System.err.println("Error: " + error.getMessage())
).get();

// Update shadow reported state
UpdateShadowRequest updateReq = new UpdateShadowRequest();
updateReq.thingName = "myThing";
updateReq.state = new ShadowState();
updateReq.state.reported = new HashMap<>();
updateReq.state.reported.put("temperature", 25.0);
shadowClient.PublishUpdateShadow(updateReq, QualityOfService.AT_LEAST_ONCE).get();
```

## Sample Applications

Three sample applications are included:

### Publish/Subscribe Sample

Two publishers send one message per second to a topic. A subscriber receives
and prints the messages. Demonstrates both blocking and non-blocking publish.

```sh
$ mvn exec:java -pl aws-iot-device-sdk-java-samples \
  -Dexec.mainClass="com.amazonaws.services.iot.client.sample.pubSub.PublishSubscribeSample" \
  -Dexec.args="-clientEndpoint <prefix>.iot.<region>.amazonaws.com \
    -clientId <unique client id> \
    -certificateFile <certificate file> \
    -privateKeyFile <private key file>"
```

### Shadow Sample

Demonstrates shadow state synchronization. The device reports `windowOpen` and
`roomTemperature` properties to the shadow. Subscribes to delta events so that
changes to the desired state (e.g., via the AWS IoT console) are applied locally.

```sh
$ mvn exec:java -pl aws-iot-device-sdk-java-samples \
  -Dexec.mainClass="com.amazonaws.services.iot.client.sample.shadow.ShadowSample" \
  -Dexec.args="-clientEndpoint <prefix>.iot.<region>.amazonaws.com \
    -clientId <unique client id> \
    -thingName <thing name> \
    -certificateFile <certificate file> \
    -privateKeyFile <private key file>"
```

### Shadow Echo Sample

Sends a shadow update with a counter, then retrieves the shadow document back.
The counter increments each iteration, demonstrating get/update/delete operations.

```sh
$ mvn exec:java -pl aws-iot-device-sdk-java-samples \
  -Dexec.mainClass="com.amazonaws.services.iot.client.sample.shadowEcho.ShadowEchoSample" \
  -Dexec.args="-clientEndpoint <prefix>.iot.<region>.amazonaws.com \
    -clientId <unique client id> \
    -thingName <thing name> \
    -certificateFile <certificate file> \
    -privateKeyFile <private key file>"
```

### Arguments

| Argument | Required | Description |
|----------|----------|-------------|
| `-clientEndpoint` | Yes | `<prefix>.iot.<region>.amazonaws.com` |
| `-clientId` | Yes | Unique client ID per connection |
| `-thingName` | Shadow samples | AWS IoT thing name |
| `-certificateFile` | TLS auth | X.509 certificate PEM file |
| `-privateKeyFile` | TLS auth | Private key PEM file |
| `-awsAccessKeyId` | WebSocket auth | IAM access key ID |
| `-awsSecretAccessKey` | WebSocket auth | IAM secret access key |
| `-sessionToken` | Optional | Session token for temporary credentials |

## Migration from v1

### Key Changes

| v1 SDK | v2 SDK |
|--------|--------|
| `com.amazonaws:aws-iot-device-sdk-java` | `software.amazon.awssdk.iotdevicesdk:aws-iot-device-sdk` |
| Eclipse Paho MQTT client | AWS Common Runtime (CRT) |
| Java 7+ | Java 8+ |
| `AWSIotMqttClient` | `AwsIotMqttConnectionBuilder` + `MqttClientConnection` |
| `AWSIotDevice` with annotations | `IotShadowClient` with explicit pub/sub |
| `AWSIotQos.QOS0 / QOS1` | `QualityOfService.AT_MOST_ONCE / AT_LEAST_ONCE` |
| Blocking/callback API | `CompletableFuture`-based async API |
| `client.connect()` | `connection.connect().get()` |
| `client.publish(topic, payload)` | `connection.publish(new MqttMessage(...)).get()` |
| `device.get() / update() / delete()` | `shadowClient.PublishGetShadow() / PublishUpdateShadow() / PublishDeleteShadow()` |

### Connection Builder

v1 required manually loading certificates into a `KeyStore`. The v2 SDK loads
certificate and key files directly:

```java
// v1
KeyStorePasswordPair pair = SampleUtil.getKeyStorePasswordPair(certFile, keyFile);
AWSIotMqttClient client = new AWSIotMqttClient(endpoint, clientId, pair.keyStore, pair.keyPassword);

// v2
AwsIotMqttConnectionBuilder builder = AwsIotMqttConnectionBuilder.newMtlsBuilderFromPath(certFile, keyFile);
builder.withEndpoint(endpoint).withClientId(clientId);
MqttClientConnection connection = builder.build();
builder.close();
```

### Shadow Operations

v1 provided an annotation-based model (`@AWSIotDeviceProperty`) for automatic
shadow synchronization. In v2, shadow operations are explicit using `IotShadowClient`:

```java
// v1 - annotation model
public class MyDevice extends AWSIotDevice {
    @AWSIotDeviceProperty
    private String myProperty;
}

// v2 - explicit shadow operations
IotShadowClient shadowClient = new IotShadowClient(connection);
shadowClient.SubscribeToShadowDeltaUpdatedEvents(...);
shadowClient.PublishUpdateShadow(...);
```

## API Documentation

* [AWS IoT Device SDK for Java v2 API docs][v2-api-docs]
* [AWS CRT Java API docs][crt-api-docs]
* [AWS IoT Developer Guide][iot-dev-guide]

## License

This SDK is distributed under the [Apache License, Version 2.0][apache-license-2].
See LICENSE.txt and NOTICE.txt.

[v1-sdk]: https://github.com/aws/aws-iot-device-sdk-java
[v2-sdk]: https://github.com/aws/aws-iot-device-sdk-java-v2
[aws-crt-java]: https://github.com/awslabs/aws-crt-java
[v2-api-docs]: https://aws.github.io/aws-iot-device-sdk-java-v2/
[crt-api-docs]: https://awslabs.github.io/aws-crt-java/
[iot-dev-guide]: https://docs.aws.amazon.com/iot/latest/developerguide/
[apache-license-2]: http://www.apache.org/licenses/LICENSE-2.0
