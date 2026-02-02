package com.orderimagebot;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public class WorkflowEditorActivity extends AppCompatActivity {
    
    private LinearLayout stepsContainer;
    private Button addStepButton;
    private Button saveWorkflowButton;
    private Button loadDefaultButton;
    private SharedPreferences prefs;
    private List<StepView> stepViews = new ArrayList<>();
    
    private class StepView {
        EditText textMessageEdit;
        EditText imageLinkEdit;
        EditText videoLinkEdit;
        CheckBox expectsImageCheck;
        Button deleteButton;
        View containerView;
    }
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_workflow_editor);
        
        prefs = getSharedPreferences("BotData", MODE_PRIVATE);
        
        stepsContainer = findViewById(R.id.stepsContainer);
        addStepButton = findViewById(R.id.addStepButton);
        saveWorkflowButton = findViewById(R.id.saveWorkflowButton);
        loadDefaultButton = findViewById(R.id.loadDefaultButton);
        
        loadWorkflow();
        
        addStepButton.setOnClickListener(v -> addStep("", "", "", false));
        saveWorkflowButton.setOnClickListener(v -> saveWorkflow());
        loadDefaultButton.setOnClickListener(v -> loadDefaultWorkflow());
    }
    
    private void loadWorkflow() {
        String workflowJson = prefs.getString("workflow_steps", "");
        
        if (workflowJson.isEmpty()) {
            // Load default
            for (BotService.WorkflowStep step : BotService.getDefaultWorkflow()) {
                addStep(step.textMessage, step.imageLink, step.videoLink, step.expectsImage);
            }
        } else {
            try {
                JSONArray array = new JSONArray(workflowJson);
                for (int i = 0; i < array.length(); i++) {
                    JSONObject obj = array.getJSONObject(i);
                    addStep(
                        obj.optString("textMessage", ""),
                        obj.optString("imageLink", ""),
                        obj.optString("videoLink", ""),
                        obj.getBoolean("expectsImage")
                    );
                }
            } catch (JSONException e) {
                Toast.makeText(this, "Error loading workflow", Toast.LENGTH_SHORT).show();
            }
        }
    }
    
    private void addStep(String textMessage, String imageLink, String videoLink, boolean expectsImage) {
        View stepView = getLayoutInflater().inflate(R.layout.step_item, stepsContainer, false);
        
        StepView sv = new StepView();
        sv.containerView = stepView;
        sv.textMessageEdit = stepView.findViewById(R.id.stepTextMessageEdit);
        sv.imageLinkEdit = stepView.findViewById(R.id.stepImageLinkEdit);
        sv.videoLinkEdit = stepView.findViewById(R.id.stepVideoLinkEdit);
        sv.expectsImageCheck = stepView.findViewById(R.id.expectsImageCheck);
        sv.deleteButton = stepView.findViewById(R.id.deleteStepButton);
        
        sv.textMessageEdit.setText(textMessage);
        sv.imageLinkEdit.setText(imageLink);
        sv.videoLinkEdit.setText(videoLink);
        sv.expectsImageCheck.setChecked(expectsImage);
        
        final StepView finalSv = sv;
        sv.deleteButton.setOnClickListener(v -> {
            stepsContainer.removeView(finalSv.containerView);
            stepViews.remove(finalSv);
            updateStepNumbers();
        });
        
        stepViews.add(sv);
        stepsContainer.addView(stepView);
        updateStepNumbers();
    }
    
    private void updateStepNumbers() {
        for (int i = 0; i < stepViews.size(); i++) {
            View container = stepViews.get(i).containerView;
            android.widget.TextView stepNumber = container.findViewById(R.id.stepNumberText);
            stepNumber.setText("Step " + (i + 1));
        }
    }
    
    private void saveWorkflow() {
        if (stepViews.isEmpty()) {
            Toast.makeText(this, "Add at least one step!", Toast.LENGTH_SHORT).show();
            return;
        }
        
        try {
            JSONArray array = new JSONArray();
            for (StepView sv : stepViews) {
                String textMsg = sv.textMessageEdit.getText().toString().trim();
                String imageLink = sv.imageLinkEdit.getText().toString().trim();
                String videoLink = sv.videoLinkEdit.getText().toString().trim();
                
                // At least one field must have content
                if (textMsg.isEmpty() && imageLink.isEmpty() && videoLink.isEmpty()) {
                    Toast.makeText(this, "Each step needs at least text, image link, or video link!", Toast.LENGTH_SHORT).show();
                    return;
                }
                
                JSONObject obj = new JSONObject();
                obj.put("textMessage", textMsg);
                obj.put("imageLink", imageLink);
                obj.put("videoLink", videoLink);
                obj.put("expectsImage", sv.expectsImageCheck.isChecked());
                array.put(obj);
            }
            
            prefs.edit().putString("workflow_steps", array.toString()).apply();
            Toast.makeText(this, "Workflow saved!", Toast.LENGTH_SHORT).show();
            finish();
            
        } catch (JSONException e) {
            Toast.makeText(this, "Error saving workflow", Toast.LENGTH_SHORT).show();
        }
    }
    
    private void loadDefaultWorkflow() {
        stepsContainer.removeAllViews();
        stepViews.clear();
        
        for (BotService.WorkflowStep step : BotService.getDefaultWorkflow()) {
            addStep(step.textMessage, step.imageLink, step.videoLink, step.expectsImage);
        }
        
        Toast.makeText(this, "Default workflow loaded", Toast.LENGTH_SHORT).show();
    }
}
