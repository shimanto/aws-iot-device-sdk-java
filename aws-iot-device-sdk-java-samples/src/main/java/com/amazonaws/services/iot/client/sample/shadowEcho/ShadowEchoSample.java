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

package com.amazonaws.services.iot.client.sample.shadowEcho;

import java.util.HashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import software.amazon.awssdk.crt.mqtt.MqttClientConnection;
import software.amazon.awssdk.crt.mqtt.QualityOfService;
import software.amazon.awssdk.iot.iotshadow.IotShadowClient;
import software.amazon.awssdk.iot.iotshadow.model.DeleteShadowRequest;
import software.amazon.awssdk.iot.iotshadow.model.DeleteShadowSubscriptionRequest;
import software.amazon.awssdk.iot.iotshadow.model.ErrorResponse;
import software.amazon.awssdk.iot.iotshadow.model.GetShadowRequest;
import software.amazon.awssdk.iot.iotshadow.model.GetShadowResponse;
import software.amazon.awssdk.iot.iotshadow.model.GetShadowSubscriptionRequest;
import software.amazon.awssdk.iot.iotshadow.model.ShadowState;
import software.amazon.awssdk.iot.iotshadow.model.UpdateShadowRequest;
import software.amazon.awssdk.iot.iotshadow.model.UpdateShadowResponse;
import software.amazon.awssdk.iot.iotshadow.model.UpdateShadowSubscriptionRequest;

import com.amazonaws.services.iot.client.sample.sampleUtil.CommandArguments;
import com.amazonaws.services.iot.client.sample.sampleUtil.SampleUtil;

/**
 * This example demonstrates how to use the AWS IoT Device SDK v2 to directly
 * access the shadow document using get/update/delete operations.
 *
 * It sends a shadow update with a counter, then retrieves the shadow back,
 * incrementing the counter each iteration.
 */
public class ShadowEchoSample {

    private static final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    private static volatile CompletableFuture<GetShadowResponse> getResponseFuture;
    private static volatile CompletableFuture<UpdateShadowResponse> updateResponseFuture;

    public static void main(String[] args) throws Exception {
        CommandArguments arguments = CommandArguments.parse(args);
        String thingName = arguments.getNotNull("thingName", SampleUtil.getConfig("thingName"));

        MqttClientConnection connection = SampleUtil.initConnection(arguments);

        // Connect
        CompletableFuture<Boolean> connected = connection.connect();
        connected.get();
        System.out.println("Connected to AWS IoT.");

        IotShadowClient shadowClient = new IotShadowClient(connection);

        // Subscribe to get shadow accepted/rejected
        GetShadowSubscriptionRequest getSubReq = new GetShadowSubscriptionRequest();
        getSubReq.thingName = thingName;
        shadowClient.SubscribeToGetShadowAccepted(
            getSubReq,
            QualityOfService.AT_LEAST_ONCE,
            (GetShadowResponse response) -> {
                CompletableFuture<GetShadowResponse> f = getResponseFuture;
                if (f != null) {
                    f.complete(response);
                }
            },
            (Exception ex) -> {
                System.err.println("Error in get accepted subscription: " + ex.getMessage());
            }
        ).get();

        shadowClient.SubscribeToGetShadowRejected(
            getSubReq,
            QualityOfService.AT_LEAST_ONCE,
            (ErrorResponse error) -> {
                System.err.println("Get shadow rejected: " + error.code + " - " + error.message);
                CompletableFuture<GetShadowResponse> f = getResponseFuture;
                if (f != null) {
                    f.completeExceptionally(new RuntimeException(error.message));
                }
            },
            (Exception ex) -> {
                System.err.println("Error in get rejected subscription: " + ex.getMessage());
            }
        ).get();

        // Subscribe to update shadow accepted/rejected
        UpdateShadowSubscriptionRequest updateSubReq = new UpdateShadowSubscriptionRequest();
        updateSubReq.thingName = thingName;
        shadowClient.SubscribeToUpdateShadowAccepted(
            updateSubReq,
            QualityOfService.AT_LEAST_ONCE,
            (UpdateShadowResponse response) -> {
                CompletableFuture<UpdateShadowResponse> f = updateResponseFuture;
                if (f != null) {
                    f.complete(response);
                }
            },
            (Exception ex) -> {
                System.err.println("Error in update accepted subscription: " + ex.getMessage());
            }
        ).get();

        shadowClient.SubscribeToUpdateShadowRejected(
            updateSubReq,
            QualityOfService.AT_LEAST_ONCE,
            (ErrorResponse error) -> {
                System.err.println("Update shadow rejected: " + error.code + " - " + error.message);
                CompletableFuture<UpdateShadowResponse> f = updateResponseFuture;
                if (f != null) {
                    f.completeExceptionally(new RuntimeException(error.message));
                }
            },
            (Exception ex) -> {
                System.err.println("Error in update rejected subscription: " + ex.getMessage());
            }
        ).get();

        // Subscribe to delete shadow accepted (for initial cleanup)
        DeleteShadowSubscriptionRequest deleteSubReq = new DeleteShadowSubscriptionRequest();
        deleteSubReq.thingName = thingName;
        shadowClient.SubscribeToDeleteShadowAccepted(
            deleteSubReq,
            QualityOfService.AT_LEAST_ONCE,
            (response) -> {
                System.out.println("Shadow deleted successfully.");
            },
            (Exception ex) -> {
                System.err.println("Error in delete subscription: " + ex.getMessage());
            }
        ).get();

        System.out.println("Subscriptions established. Starting echo loop...");

        // Delete existing shadow document if any
        DeleteShadowRequest deleteReq = new DeleteShadowRequest();
        deleteReq.thingName = thingName;
        shadowClient.PublishDeleteShadow(deleteReq, QualityOfService.AT_LEAST_ONCE).get();
        Thread.sleep(1000);

        long counter = 1;

        while (true) {
            // Update shadow with current counter
            updateResponseFuture = new CompletableFuture<>();

            UpdateShadowRequest updateReq = new UpdateShadowRequest();
            updateReq.thingName = thingName;
            updateReq.state = new ShadowState();
            updateReq.state.reported = new HashMap<>();
            updateReq.state.reported.put("counter", counter);
            updateReq.state.desired = new HashMap<>();
            updateReq.state.desired.put("counter", counter + 1);

            shadowClient.PublishUpdateShadow(updateReq, QualityOfService.AT_LEAST_ONCE).get();
            System.out.println(System.currentTimeMillis() + ": >>> update counter=" + counter);

            try {
                UpdateShadowResponse updateResp = updateResponseFuture.get(10, TimeUnit.SECONDS);
                System.out.println(System.currentTimeMillis() + ": update accepted, version=" + updateResp.version);
            } catch (Exception e) {
                System.out.println(System.currentTimeMillis() + ": update failed: " + e.getMessage());
                Thread.sleep(1000);
                continue;
            }

            // Get the shadow back
            getResponseFuture = new CompletableFuture<>();

            GetShadowRequest getReq = new GetShadowRequest();
            getReq.thingName = thingName;
            shadowClient.PublishGetShadow(getReq, QualityOfService.AT_LEAST_ONCE).get();

            try {
                GetShadowResponse getResp = getResponseFuture.get(10, TimeUnit.SECONDS);
                System.out.println(System.currentTimeMillis() + ": <<< " + gson.toJson(getResp));

                // Extract counter from desired state for next iteration
                if (getResp.state != null && getResp.state.desired != null) {
                    Object counterObj = getResp.state.desired.get("counter");
                    if (counterObj instanceof Number) {
                        counter = ((Number) counterObj).longValue();
                    }
                }
            } catch (Exception e) {
                System.out.println(System.currentTimeMillis() + ": get failed: " + e.getMessage());
                counter++;
            }

            Thread.sleep(1000);
        }
    }
}
