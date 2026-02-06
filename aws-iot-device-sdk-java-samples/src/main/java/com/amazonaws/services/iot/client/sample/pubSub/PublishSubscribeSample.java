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

package com.amazonaws.services.iot.client.sample.pubSub;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import software.amazon.awssdk.crt.mqtt.MqttClientConnection;
import software.amazon.awssdk.crt.mqtt.MqttMessage;
import software.amazon.awssdk.crt.mqtt.QualityOfService;

import com.amazonaws.services.iot.client.sample.sampleUtil.CommandArguments;
import com.amazonaws.services.iot.client.sample.sampleUtil.SampleUtil;

/**
 * This example uses the AWS IoT Device SDK v2 to subscribe to a topic and
 * publish messages to it. Both blocking and non-blocking (fire-and-forget)
 * publishing are demonstrated.
 */
public class PublishSubscribeSample {

    private static final String TEST_TOPIC = "sdk/test/java";
    private static final QualityOfService QOS = QualityOfService.AT_LEAST_ONCE;

    public static class BlockingPublisher implements Runnable {
        private final MqttClientConnection connection;

        public BlockingPublisher(MqttClientConnection connection) {
            this.connection = connection;
        }

        @Override
        public void run() {
            long counter = 1;
            while (true) {
                String payload = "hello from blocking publisher - " + (counter++);
                try {
                    MqttMessage message = new MqttMessage(TEST_TOPIC, payload.getBytes(StandardCharsets.UTF_8), QOS, false);
                    connection.publish(message).get(); // blocks until PUBACK
                    System.out.println(System.currentTimeMillis() + ": >>> " + payload);
                } catch (Exception e) {
                    System.out.println(System.currentTimeMillis() + ": publish failed for " + payload);
                }

                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    System.out.println(System.currentTimeMillis() + ": BlockingPublisher was interrupted");
                    return;
                }
            }
        }
    }

    public static class NonBlockingPublisher implements Runnable {
        private final MqttClientConnection connection;

        public NonBlockingPublisher(MqttClientConnection connection) {
            this.connection = connection;
        }

        @Override
        public void run() {
            long counter = 1;
            while (true) {
                String payload = "hello from non-blocking publisher - " + (counter++);
                try {
                    MqttMessage message = new MqttMessage(TEST_TOPIC, payload.getBytes(StandardCharsets.UTF_8), QOS, false);
                    connection.publish(message); // fire-and-forget (non-blocking)
                    System.out.println(System.currentTimeMillis() + ": >>> " + payload);
                } catch (Exception e) {
                    System.out.println(System.currentTimeMillis() + ": publish failed for " + payload);
                }

                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    System.out.println(System.currentTimeMillis() + ": NonBlockingPublisher was interrupted");
                    return;
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        CommandArguments arguments = CommandArguments.parse(args);
        MqttClientConnection connection = SampleUtil.initConnection(arguments);

        // Connect
        CompletableFuture<Boolean> connected = connection.connect();
        boolean sessionPresent = connected.get();
        System.out.println("Connected to AWS IoT. Session present: " + sessionPresent);

        // Subscribe to the test topic
        connection.subscribe(TEST_TOPIC, QOS, (message) -> {
            String payload = new String(message.getPayload(), StandardCharsets.UTF_8);
            System.out.println(System.currentTimeMillis() + ": <<< " + payload);
        }).get();
        System.out.println("Subscribed to topic: " + TEST_TOPIC);

        // Start publisher threads
        Thread blockingPublishThread = new Thread(new BlockingPublisher(connection));
        Thread nonBlockingPublishThread = new Thread(new NonBlockingPublisher(connection));

        blockingPublishThread.start();
        nonBlockingPublishThread.start();

        blockingPublishThread.join();
        nonBlockingPublishThread.join();
    }
}
