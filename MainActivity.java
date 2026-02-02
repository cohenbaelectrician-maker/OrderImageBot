package com.orderimagebot;

import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    
    private Switch botEnabledSwitch;
    private EditText triggerPhraseEdit;
    private EditText timeoutHoursEdit;
    private Button saveSettingsButton;
    private Button editWorkflowButton;
    private Button permissionButton;
    private Button clearDataButton;
    private Button resetToDefaultButton;
    private TextView statusText;
    
    private SharedPreferences prefs;
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        
        prefs = getSharedPreferences("BotData", MODE_PRIVATE);
        
        botEnabledSwitch = findViewById(R.id.botEnabledSwitch);
        triggerPhraseEdit = findViewById(R.id.triggerPhraseEdit);
        timeoutHoursEdit = findViewById(R.id.timeoutHoursEdit);
        saveSettingsButton = findViewById(R.id.saveSettingsButton);
        editWorkflowButton = findViewById(R.id.editWorkflowButton);
        permissionButton = findViewById(R.id.permissionButton);
        clearDataButton = findViewById(R.id.clearDataButton);
        resetToDefaultButton = findViewById(R.id.resetToDefaultButton);
        statusText = findViewById(R.id.statusText);
        
        loadSettings();
        updateStatus();
        
        permissionButton.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            startActivity(intent);
        });
        
        botEnabledSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean("bot_enabled", isChecked).apply();
            updateStatus();
        });
        
        saveSettingsButton.setOnClickListener(v -> saveSettings());
        
        editWorkflowButton.setOnClickListener(v -> {
            Intent intent = new Intent(this, WorkflowEditorActivity.class);
            startActivity(intent);
        });
        
        clearDataButton.setOnClickListener(v -> {
            prefs.edit().putString("conversations", "{}").apply();
            Toast.makeText(this, "Conversations cleared!", Toast.LENGTH_SHORT).show();
        });
        
        resetToDefaultButton.setOnClickListener(v -> {
            prefs.edit()
                .putString("trigger_phrase", "let's complete my order")
                .putLong("conversation_timeout_hours", 24)
                .putString("workflow_steps", "")
                .apply();
            loadSettings();
            Toast.makeText(this, "Reset to default settings!", Toast.LENGTH_SHORT).show();
        });
    }
    
    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
    }
    
    private void loadSettings() {
        botEnabledSwitch.setChecked(prefs.getBoolean("bot_enabled", true));
        triggerPhraseEdit.setText(prefs.getString("trigger_phrase", "let's complete my order"));
        timeoutHoursEdit.setText(String.valueOf(prefs.getLong("conversation_timeout_hours", 24)));
    }
    
    private void saveSettings() {
        String trigger = triggerPhraseEdit.getText().toString().trim();
        String timeoutStr = timeoutHoursEdit.getText().toString().trim();
        
        if (trigger.isEmpty()) {
            Toast.makeText(this, "Trigger phrase cannot be empty", Toast.LENGTH_SHORT).show();
            return;
        }
        
        long timeout = 24;
        try {
            timeout = Long.parseLong(timeoutStr);
            if (timeout < 1 || timeout > 168) {
                Toast.makeText(this, "Timeout must be between 1-168 hours", Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Invalid timeout value", Toast.LENGTH_SHORT).show();
            return;
        }
        
        prefs.edit()
            .putString("trigger_phrase", trigger)
            .putLong("conversation_timeout_hours", timeout)
            .apply();
        
        Toast.makeText(this, "Settings saved!", Toast.LENGTH_SHORT).show();
    }
    
    private void updateStatus() {
        boolean hasPermission = isNotificationServiceEnabled();
        boolean botEnabled = botEnabledSwitch.isChecked();
        
        String status;
        if (!hasPermission) {
            status = "⚠️ Permission Required\n\nGrant notification access to start";
        } else if (!botEnabled) {
            status = "⏸️ Bot Disabled\n\nTurn on the switch to enable";
        } else {
            status = "✅ Bot Active & Ready\n\nListening for messages...";
        }
        
        statusText.setText(status);
    }
    
    private boolean isNotificationServiceEnabled() {
        String pkgName = getPackageName();
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (flat != null && !flat.isEmpty()) {
            String[] names = flat.split(":");
            for (String name : names) {
                ComponentName cn = ComponentName.unflattenFromString(name);
                if (cn != null && cn.getPackageName().equals(pkgName)) {
                    return true;
                }
            }
        }
        return false;
    }
}
