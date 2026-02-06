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

package com.amazonaws.services.iot.client.sample.shadow;

import java.util.HashMap;
import java.util.Random;
import java.util.concurrent.CompletableFuture;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import software.amazon.awssdk.crt.mqtt.MqttClientConnection;
import software.amazon.awssdk.crt.mqtt.QualityOfService;
import software.amazon.awssdk.iot.iotshadow.IotShadowClient;
import software.amazon.awssdk.iot.iotshadow.model.ShadowDeltaUpdatedEvent;
import software.amazon.awssdk.iot.iotshadow.model.ShadowDeltaUpdatedSubscriptionRequest;
import software.amazon.awssdk.iot.iotshadow.model.ShadowState;
import software.amazon.awssdk.iot.iotshadow.model.UpdateShadowRequest;
import software.amazon.awssdk.iot.iotshadow.model.UpdateShadowSubscriptionRequest;

import com.amazonaws.services.iot.client.sample.sampleUtil.CommandArguments;
import com.amazonaws.services.iot.client.sample.sampleUtil.SampleUtil;

/**
 * This example demonstrates how to use the AWS IoT Device SDK v2 shadow service
 * to keep a device synchronized with its shadow in the cloud.
 *
 * The device has two properties: windowOpen (boolean) and roomTemperature (float).
 * The device periodically reports its state to the shadow. When the desired state
 * changes (e.g., via the AWS IoT console), the delta callback is invoked and
 * the device updates its local state accordingly.
 */
public class ShadowSample {

    private static final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private static final Random random = new Random();

    // Local device state
    private static volatile boolean windowOpen = false;
    private static volatile float roomTemperature = 22.0f;

    public static void main(String[] args) throws Exception {
        CommandArguments arguments = CommandArguments.parse(args);
        String thingName = arguments.getNotNull("thingName", SampleUtil.getConfig("thingName"));

        MqttClientConnection connection = SampleUtil.initConnection(arguments);

        // Connect
        CompletableFuture<Boolean> connected = connection.connect();
        connected.get();
        System.out.println("Connected to AWS IoT.");

        IotShadowClient shadowClient = new IotShadowClient(connection);

        // Subscribe to shadow delta events (fired when desired != reported)
        ShadowDeltaUpdatedSubscriptionRequest deltaSubReq = new ShadowDeltaUpdatedSubscriptionRequest();
        deltaSubReq.thingName = thingName;
        shadowClient.SubscribeToShadowDeltaUpdatedEvents(
            deltaSubReq,
            QualityOfService.AT_LEAST_ONCE,
            (ShadowDeltaUpdatedEvent event) -> {
                System.out.println(System.currentTimeMillis() + " <<< Shadow delta received:");
                System.out.println(gson.toJson(event.state));

                if (event.state != null) {
                    Object windowValue = event.state.get("windowOpen");
                    if (windowValue instanceof Boolean) {
                        windowOpen = (Boolean) windowValue;
                        System.out.println(System.currentTimeMillis()
                            + " <<< desired window state: " + (windowOpen ? "open" : "closed"));
                    }
                }
            },
            (Exception ex) -> {
                System.err.println("Error in delta subscription: " + ex.getMessage());
            }
        ).get();
        System.out.println("Subscribed to shadow delta events for " + thingName);

        // Subscribe to update accepted (to confirm our reports)
        UpdateShadowSubscriptionRequest updateSubReq = new UpdateShadowSubscriptionRequest();
        updateSubReq.thingName = thingName;
        shadowClient.SubscribeToUpdateShadowAccepted(
            updateSubReq,
            QualityOfService.AT_LEAST_ONCE,
            (response) -> {
                System.out.println(System.currentTimeMillis() + " Shadow update accepted, version: " + response.version);
            },
            (Exception ex) -> {
                System.err.println("Error in update accepted subscription: " + ex.getMessage());
            }
        ).get();

        // Periodically report device state to the shadow
        System.out.println("Starting device state reporting loop...");
        while (true) {
            // Simulate reading sensor data
            float minTemperature = 20.0f;
            float maxTemperature = 85.0f;
            roomTemperature = random.nextFloat() * (maxTemperature - minTemperature) + minTemperature;

            System.out.println(System.currentTimeMillis()
                + " >>> reported window state: " + (windowOpen ? "open" : "closed"));
            System.out.println(System.currentTimeMillis()
                + " >>> reported room temperature: " + roomTemperature);

            // Build and publish the shadow update
            UpdateShadowRequest updateReq = new UpdateShadowRequest();
            updateReq.thingName = thingName;
            updateReq.state = new ShadowState();
            updateReq.state.reported = new HashMap<>();
            updateReq.state.reported.put("windowOpen", windowOpen);
            updateReq.state.reported.put("roomTemperature", roomTemperature);

            shadowClient.PublishUpdateShadow(updateReq, QualityOfService.AT_LEAST_ONCE).get();

            Thread.sleep(3000);
        }
    }
}
