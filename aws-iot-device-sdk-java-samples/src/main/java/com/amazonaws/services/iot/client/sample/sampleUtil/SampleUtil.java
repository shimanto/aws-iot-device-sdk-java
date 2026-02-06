/*
 * Copyright 2016 Amazon.com, Inc. or its affiliates. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License").
 * You may not use this file except in compliance with the License.
 * A copy of the License is located at
 *
 *  http://aws.amazon.com/apache2.0
 *
 * or in the "license" file accompanying this file. This file is distributed
 * on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either
 * express or implied. See the License for the specific language governing
 * permissions and limitations under the License.
 */

package com.amazonaws.services.iot.client.sample.sampleUtil;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import software.amazon.awssdk.crt.CRT;
import software.amazon.awssdk.crt.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.crt.mqtt.MqttClientConnection;
import software.amazon.awssdk.crt.mqtt.MqttClientConnectionEvents;
import software.amazon.awssdk.iot.AwsIotMqttConnectionBuilder;

/**
 * Helper class for building AWS IoT MQTT connections using the v2 SDK.
 * Supports both X.509 certificate-based (mTLS) and WebSocket (IAM credentials)
 * connection types.
 */
public class SampleUtil {

    private static final String PropertyFile = "aws-iot-sdk-samples.properties";

    public static String getConfig(String name) {
        Properties prop = new Properties();
        URL resource = SampleUtil.class.getResource(PropertyFile);
        if (resource == null) {
            return null;
        }
        try (InputStream stream = resource.openStream()) {
            prop.load(stream);
        } catch (IOException e) {
            return null;
        }
        String value = prop.getProperty(name);
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value;
    }

    /**
     * Build an MQTT connection from command-line arguments.
     *
     * For TLS mutual authentication, provide:
     *   -clientEndpoint, -clientId, -certificateFile, -privateKeyFile
     *
     * For WebSocket with IAM credentials, provide:
     *   -clientEndpoint, -clientId, -awsAccessKeyId, -awsSecretAccessKey
     *   (optionally -sessionToken)
     *
     * If no explicit credentials are provided for WebSocket, the default
     * credential provider chain (env vars, ~/.aws/credentials, IMDS) is used.
     */
    public static MqttClientConnection initConnection(CommandArguments arguments) {
        String clientEndpoint = arguments.getNotNull("clientEndpoint", getConfig("clientEndpoint"));
        String clientId = arguments.getNotNull("clientId", getConfig("clientId"));
        String certificateFile = arguments.get("certificateFile", getConfig("certificateFile"));
        String privateKeyFile = arguments.get("privateKeyFile", getConfig("privateKeyFile"));

        MqttClientConnectionEvents callbacks = new MqttClientConnectionEvents() {
            @Override
            public void onConnectionInterrupted(int errorCode) {
                if (errorCode != 0) {
                    System.out.println("Connection interrupted: " + errorCode + " - " + CRT.awsErrorString(errorCode));
                }
            }

            @Override
            public void onConnectionResumed(boolean sessionPresent) {
                System.out.println("Connection resumed: " + (sessionPresent ? "existing session" : "clean session"));
            }
        };

        AwsIotMqttConnectionBuilder builder = null;
        try {
            if (certificateFile != null && privateKeyFile != null) {
                // MQTT over TLS 1.2 with X.509 certificate-based mutual authentication
                builder = AwsIotMqttConnectionBuilder.newMtlsBuilderFromPath(certificateFile, privateKeyFile);
            } else {
                // MQTT over WebSocket with AWS credentials
                builder = AwsIotMqttConnectionBuilder.newDefaultBuilder();
                builder.withWebsockets(true);
                builder.withWebsocketSigningRegion(extractRegion(clientEndpoint));

                String awsAccessKeyId = arguments.get("awsAccessKeyId", getConfig("awsAccessKeyId"));
                String awsSecretAccessKey = arguments.get("awsSecretAccessKey", getConfig("awsSecretAccessKey"));
                String sessionToken = arguments.get("sessionToken", getConfig("sessionToken"));

                if (awsAccessKeyId != null && awsSecretAccessKey != null) {
                    StaticCredentialsProvider.StaticCredentialsProviderBuilder credBuilder =
                        new StaticCredentialsProvider.StaticCredentialsProviderBuilder();
                    credBuilder.withAccessKeyId(awsAccessKeyId.getBytes(StandardCharsets.UTF_8));
                    credBuilder.withSecretAccessKey(awsSecretAccessKey.getBytes(StandardCharsets.UTF_8));
                    if (sessionToken != null) {
                        credBuilder.withSessionToken(sessionToken.getBytes(StandardCharsets.UTF_8));
                    }
                    builder.withWebsocketCredentialsProvider(credBuilder.build());
                }
                // If no explicit credentials, the default credential chain is used automatically.
            }

            builder.withConnectionEventCallbacks(callbacks)
                   .withEndpoint(clientEndpoint)
                   .withClientId(clientId)
                   .withCleanSession(true);

            return builder.build();
        } finally {
            if (builder != null) {
                builder.close();
            }
        }
    }

    /**
     * Extract the AWS region from an IoT endpoint.
     * Endpoint format: &lt;prefix&gt;.iot.&lt;region&gt;.amazonaws.com
     */
    static String extractRegion(String endpoint) {
        String[] parts = endpoint.split("\\.");
        for (int i = 0; i < parts.length; i++) {
            if ("iot".equals(parts[i]) && i + 1 < parts.length) {
                return parts[i + 1];
            }
        }
        return "us-east-1";
    }
}
