package com.orderimagebot;

import android.app.Notification;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class BotService extends NotificationListenerService {
    
    private static final String TAG = "OrderImageBot";
    private static final String WHATSAPP_PACKAGE = "com.whatsapp";
    private static final String WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b";
    
    private SharedPreferences prefs;
    private Map<String, ConversationState> conversations = new HashMap<>();
    
    private class ConversationState {
        int currentStep;
        String orderNumber;
        long lastMessageTime;
        
        ConversationState() {
            this.currentStep = 0;
            this.lastMessageTime = System.currentTimeMillis();
        }
    }
    
    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("BotData", MODE_PRIVATE);
        loadConversations();
    }
    
    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        String packageName = sbn.getPackageName();
        
        if (!packageName.equals(WHATSAPP_PACKAGE) && !packageName.equals(WHATSAPP_BUSINESS_PACKAGE)) {
            return;
        }
        
        if (!prefs.getBoolean("bot_enabled", true)) {
            return;
        }
        
        Notification notification = sbn.getNotification();
        if (notification == null) return;
        
        Bundle extras = notification.extras;
        if (extras == null) return;
        
        String contactName = extras.getString(Notification.EXTRA_TITLE);
        String messageText = extras.getString(Notification.EXTRA_TEXT);
        
        if (contactName == null || messageText == null) return;
        
        if (contactName.contains("@") || contactName.contains(":")) {
            return;
        }
        
        processMessage(sbn, contactName, messageText);
    }
    
    private void processMessage(StatusBarNotification sbn, String contact, String message) {
        ConversationState conv = conversations.get(contact);
        if (conv == null) {
            conv = new ConversationState();
            conversations.put(contact, conv);
        }
        
        conv.lastMessageTime = System.currentTimeMillis();
        
        String lowerMessage = message.toLowerCase();
        String triggerPhrase = prefs.getString("trigger_phrase", "let's complete my order").toLowerCase();
        
        // Check for trigger phrase
        if (lowerMessage.contains(triggerPhrase)) {
            conv.currentStep = 1;
            List<WorkflowStep> steps = loadWorkflow();
            if (!steps.isEmpty()) {
                sendStepMessages(sbn, steps.get(0), conv.orderNumber);
            }
            saveConversations();
            return;
        }
        
        handleStep(sbn, conv, message);
        saveConversations();
    }
    
    private void handleStep(StatusBarNotification sbn, ConversationState conv, String message) {
        if (conv.currentStep == 0) {
            return;
        }
        
        List<WorkflowStep> steps = loadWorkflow();
        if (conv.currentStep > steps.size()) {
            return;
        }
        
        WorkflowStep currentStep = steps.get(conv.currentStep - 1);
        
        // Check if message matches expected type
        boolean isImage = message.toLowerCase().contains("image") || 
                         message.toLowerCase().contains("photo") ||
                         message.toLowerCase().contains("📷");
        
        if (currentStep.expectsImage && !isImage) {
            return; // Waiting for image
        }
        
        if (!currentStep.expectsImage && isImage) {
            return; // Waiting for text
        }
        
        // Save order number if first step
        if (conv.currentStep == 1 && !isImage) {
            conv.orderNumber = message.trim();
        }
        
        // Move to next step
        conv.currentStep++;
        
        // Send next messages
        if (conv.currentStep <= steps.size()) {
            WorkflowStep nextStep = steps.get(conv.currentStep - 1);
            sendStepMessages(sbn, nextStep, conv.orderNumber);
        }
    }
    
    public static class WorkflowStep {
        public String textMessage;
        public String imageLink;
        public String videoLink;
        public boolean expectsImage;
        
        public WorkflowStep(String textMessage, String imageLink, String videoLink, boolean expectsImage) {
            this.textMessage = textMessage;
            this.imageLink = imageLink;
            this.videoLink = videoLink;
            this.expectsImage = expectsImage;
        }
    }
    
    private List<WorkflowStep> loadWorkflow() {
        List<WorkflowStep> steps = new ArrayList<>();
        
        try {
            String workflowJson = prefs.getString("workflow_steps", "");
            if (workflowJson.isEmpty()) {
                return getDefaultWorkflow();
            }
            
            JSONArray array = new JSONArray(workflowJson);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                steps.add(new WorkflowStep(
                    obj.optString("textMessage", ""),
                    obj.optString("imageLink", ""),
                    obj.optString("videoLink", ""),
                    obj.getBoolean("expectsImage")
                ));
            }
        } catch (JSONException e) {
            return getDefaultWorkflow();
        }
        
        return steps;
    }
    
    public static List<WorkflowStep> getDefaultWorkflow() {
        List<WorkflowStep> steps = new ArrayList<>();
        steps.add(new WorkflowStep("🎉 Congratulations! Please enter your order number.", "", "", false));
        steps.add(new WorkflowStep("✅ Order number received: {order_number}\n\n📸 Please send the FIRST picture.\n\nTake a photo of the FRONT VIEW of your item.", "", "", true));
        steps.add(new WorkflowStep("✅ First image received!\n\n📸 Please send the SECOND picture.\n\nTake a photo of the SIDE VIEW of your item.", "", "", true));
        steps.add(new WorkflowStep("✅ Second image received!\n\n📸 Please send the THIRD and final picture.\n\nTake a CLOSE-UP photo showing details.", "", "", true));
        steps.add(new WorkflowStep("✅ All images received!\n\nThank you! We'll contact you via WhatsApp and email if needed.\n\nOrder Number: {order_number}", "", "", false));
        return steps;
    }
    
    private void sendStepMessages(StatusBarNotification sbn, WorkflowStep step, String orderNumber) {
        // Replace placeholder in all messages
        String textMsg = step.textMessage;
        String imageMsg = step.imageLink;
        String videoMsg = step.videoLink;
        
        if (orderNumber != null && !orderNumber.isEmpty()) {
            if (textMsg != null) textMsg = textMsg.replace("{order_number}", orderNumber);
            if (imageMsg != null) imageMsg = imageMsg.replace("{order_number}", orderNumber);
            if (videoMsg != null) videoMsg = videoMsg.replace("{order_number}", orderNumber);
        }
        
        // Send text message first if present
        if (textMsg != null && !textMsg.trim().isEmpty()) {
            sendReply(sbn, textMsg);
            // Delay between messages
            try { Thread.sleep(1000); } catch (InterruptedException e) {}
        }
        
        // Send image link if present
        if (imageMsg != null && !imageMsg.trim().isEmpty()) {
            sendReply(sbn, imageMsg);
            // Delay between messages
            try { Thread.sleep(1000); } catch (InterruptedException e) {}
        }
        
        // Send video link if present
        if (videoMsg != null && !videoMsg.trim().isEmpty()) {
            sendReply(sbn, videoMsg);
        }
    }
    
    private void sendReply(StatusBarNotification sbn, String replyMessage) {
        try {
            Notification notification = sbn.getNotification();
            Notification.Action[] actions = notification.actions;
            
            if (actions != null) {
                for (Notification.Action action : actions) {
                    if (action.getRemoteInputs() != null) {
                        Intent intent = new Intent();
                        Bundle bundle = new Bundle();
                        
                        for (android.app.RemoteInput remoteInput : action.getRemoteInputs()) {
                            bundle.putCharSequence(remoteInput.getResultKey(), replyMessage);
                        }
                        
                        android.app.RemoteInput.addResultsToIntent(action.getRemoteInputs(), intent, bundle);
                        action.actionIntent.send(this, 0, intent);
                        break;
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error sending reply", e);
        }
    }
    
    private void saveConversations() {
        try {
            JSONObject data = new JSONObject();
            for (Map.Entry<String, ConversationState> entry : conversations.entrySet()) {
                JSONObject convData = new JSONObject();
                convData.put("step", entry.getValue().currentStep);
                convData.put("orderNumber", entry.getValue().orderNumber);
                convData.put("lastMessageTime", entry.getValue().lastMessageTime);
                data.put(entry.getKey(), convData);
            }
            prefs.edit().putString("conversations", data.toString()).apply();
        } catch (JSONException e) {
            Log.e(TAG, "Error saving", e);
        }
    }
    
    private void loadConversations() {
        try {
            String data = prefs.getString("conversations", "{}");
            JSONObject json = new JSONObject(data);
            
            long timeout = prefs.getLong("conversation_timeout_hours", 24) * 60 * 60 * 1000;
            
            Iterator<String> keys = json.keys();
            while (keys.hasNext()) {
                String contact = keys.next();
                JSONObject convData = json.getJSONObject(contact);
                
                ConversationState conv = new ConversationState();
                conv.currentStep = convData.getInt("step");
                conv.orderNumber = convData.optString("orderNumber", "");
                conv.lastMessageTime = convData.getLong("lastMessageTime");
                
                if (System.currentTimeMillis() - conv.lastMessageTime < timeout) {
                    conversations.put(contact, conv);
                }
            }
        } catch (JSONException e) {
            Log.e(TAG, "Error loading", e);
        }
    }
    
    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        long now = System.currentTimeMillis();
        long timeout = prefs.getLong("conversation_timeout_hours", 24) * 60 * 60 * 1000;
        conversations.entrySet().removeIf(entry -> now - entry.getValue().lastMessageTime > timeout);
    }
}
