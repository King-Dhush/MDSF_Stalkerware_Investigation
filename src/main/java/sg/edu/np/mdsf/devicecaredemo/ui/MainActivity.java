package sg.edu.np.mdsf.devicecaredemo.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import sg.edu.np.mdsf.devicecaredemo.DeviceCareController;
import sg.edu.np.mdsf.devicecaredemo.R;

/**
 * Presentation-only dashboard for the controlled classroom workflow.
 * All state transitions are delegated to {@link DeviceCareController}.
 */
public final class MainActivity extends Activity {
    private DeviceCareController controller;
    private DeviceCareController.DashboardState dashboardState;
    private boolean operationInFlight;

    private TextView environmentStatus;
    private TextView environmentDetail;
    private TextView environmentBadge;
    private TextView providerStatus;
    private TextView providerDetail;
    private TextView providerBadge;
    private TextView collectionStatus;
    private TextView collectionDetail;
    private TextView collectionBadge;
    private TextView transferStatus;
    private TextView transferDetail;
    private TextView transferBadge;

    private LinearLayout operationPanel;
    private ProgressBar operationProgress;
    private TextView operationTitle;
    private TextView operationDetail;

    private Button validateButton;
    private Button collectButton;
    private Button recordsButton;
    private Button buildButton;
    private Button sendButton;
    private Button auditButton;
    private Button resetButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        getWindow().setStatusBarColor(getColor(R.color.navy_950));
        getWindow().setNavigationBarColor(getColor(R.color.navy_950));

        controller = new DeviceCareController(this);
        bindViews();
        bindActions();
        refreshDashboard();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (controller != null && !operationInFlight) {
            refreshDashboard();
        }
    }

    @Override
    protected void onDestroy() {
        if (controller != null) {
            controller.close();
            controller = null;
        }
        super.onDestroy();
    }

    private void bindViews() {
        environmentStatus = findViewById(R.id.environment_status);
        environmentDetail = findViewById(R.id.environment_detail);
        environmentBadge = findViewById(R.id.environment_badge);
        providerStatus = findViewById(R.id.provider_status);
        providerDetail = findViewById(R.id.provider_detail);
        providerBadge = findViewById(R.id.provider_badge);
        collectionStatus = findViewById(R.id.collection_status);
        collectionDetail = findViewById(R.id.collection_detail);
        collectionBadge = findViewById(R.id.collection_badge);
        transferStatus = findViewById(R.id.transfer_status);
        transferDetail = findViewById(R.id.transfer_detail);
        transferBadge = findViewById(R.id.transfer_badge);

        operationPanel = findViewById(R.id.operation_panel);
        operationProgress = findViewById(R.id.operation_progress);
        operationTitle = findViewById(R.id.operation_title);
        operationDetail = findViewById(R.id.operation_detail);

        validateButton = findViewById(R.id.validate_button);
        collectButton = findViewById(R.id.collect_button);
        recordsButton = findViewById(R.id.records_button);
        buildButton = findViewById(R.id.build_button);
        sendButton = findViewById(R.id.send_button);
        auditButton = findViewById(R.id.audit_button);
        resetButton = findViewById(R.id.reset_button);
    }

    private void bindActions() {
        validateButton.setOnClickListener(view -> startOperation(
                getString(R.string.operation_validating),
                callback -> controller.validateTarget(callback)));

        collectButton.setOnClickListener(view -> startOperation(
                getString(R.string.operation_collecting),
                callback -> controller.collectSyntheticEvidence(callback)));

        recordsButton.setOnClickListener(view ->
                startActivity(new Intent(MainActivity.this, EvidenceListActivity.class)));

        buildButton.setOnClickListener(view -> startOperation(
                getString(R.string.operation_building),
                callback -> controller.buildBundle(callback)));

        sendButton.setOnClickListener(view -> startOperation(
                getString(R.string.operation_sending),
                callback -> controller.sendBundle(callback)));

        auditButton.setOnClickListener(view ->
                startActivity(new Intent(MainActivity.this, AuditLogActivity.class)));

        resetButton.setOnClickListener(view -> confirmReset());
    }

    private void confirmReset() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.reset_confirm_title)
                .setMessage(R.string.reset_confirm_message)
                .setNegativeButton(R.string.reset_cancel, null)
                .setPositiveButton(R.string.reset_confirm, (dialog, which) -> startOperation(
                        getString(R.string.operation_resetting),
                        callback -> controller.resetRun(callback)))
                .show();
    }

    private void refreshDashboard() {
        if (controller == null) {
            return;
        }
        try {
            dashboardState = controller.getDashboardState();
            renderDashboard(dashboardState);
        } catch (RuntimeException exception) {
            showLocalError(exception);
        }
    }

    private void renderDashboard(DeviceCareController.DashboardState state) {
        if (state == null) {
            setButtonsEnabled();
            return;
        }

        environmentStatus.setText(displayText(state.getEnvironmentStatus()));
        environmentDetail.setText(displayText(state.getEnvironmentDetail()));
        applyBadge(
                environmentBadge,
                state.isEnvironmentReady() ? R.string.status_ready_badge : R.string.status_attention_badge,
                state.isEnvironmentReady() ? BadgeTone.SUCCESS : BadgeTone.ERROR);

        providerStatus.setText(displayText(state.getProviderStatus()));
        providerDetail.setText(displayText(state.getProviderDetail()));
        applyBadge(
                providerBadge,
                state.isProviderReady() ? R.string.status_ready_badge : R.string.status_attention_badge,
                state.isProviderReady() ? BadgeTone.SUCCESS : BadgeTone.WARNING);

        collectionStatus.setText(displayText(state.getCollectionStatus()));
        collectionDetail.setText(displayText(state.getCollectionDetail()));
        applyBadge(
                collectionBadge,
                state.getCollectedItemCount() > 0
                        ? R.string.status_complete_badge
                        : R.string.status_pending_badge,
                state.getCollectedItemCount() > 0 ? BadgeTone.SUCCESS : BadgeTone.INFO);

        transferStatus.setText(displayText(state.getTransferStatus()));
        transferDetail.setText(displayText(state.getTransferDetail()));
        applyBadge(
                transferBadge,
                state.isTransferComplete()
                        ? R.string.status_complete_badge
                        : R.string.status_pending_badge,
                state.isTransferComplete() ? BadgeTone.SUCCESS : BadgeTone.INFO);

        setButtonsEnabled();
    }

    private void setButtonsEnabled() {
        boolean idle = !operationInFlight;
        validateButton.setEnabled(idle);
        auditButton.setEnabled(idle);
        resetButton.setEnabled(idle);

        if (dashboardState == null) {
            collectButton.setEnabled(false);
            recordsButton.setEnabled(false);
            buildButton.setEnabled(false);
            sendButton.setEnabled(false);
            return;
        }

        collectButton.setEnabled(idle && dashboardState.canCollect());
        recordsButton.setEnabled(idle && dashboardState.getCollectedItemCount() > 0);
        buildButton.setEnabled(idle && dashboardState.canBuildBundle());
        sendButton.setEnabled(idle && dashboardState.canSendBundle());
    }

    private void startOperation(String runningTitle, ControllerOperation operation) {
        if (operationInFlight || controller == null) {
            return;
        }

        operationInFlight = true;
        setButtonsEnabled();
        operationPanel.setVisibility(View.VISIBLE);
        operationPanel.setBackgroundResource(R.drawable.bg_operation_running);
        operationProgress.setVisibility(View.VISIBLE);
        operationTitle.setText(runningTitle);
        operationTitle.setTextColor(getColor(R.color.text_primary));
        operationDetail.setText(R.string.operation_running_detail);

        try {
            operation.start(result -> runOnUiThread(() -> completeOperation(result)));
        } catch (RuntimeException exception) {
            operationInFlight = false;
            showLocalError(exception);
            setButtonsEnabled();
        }
    }

    private void completeOperation(DeviceCareController.OperationResult result) {
        if (isFinishing() || isDestroyed()) {
            return;
        }

        operationInFlight = false;
        operationProgress.setVisibility(View.GONE);

        if (result == null) {
            operationPanel.setBackgroundResource(R.drawable.bg_operation_error);
            operationTitle.setText(R.string.operation_start_failed);
            operationTitle.setTextColor(getColor(R.color.danger_700));
            operationDetail.setText(R.string.operation_unknown_error);
        } else {
            operationPanel.setBackgroundResource(result.isSuccess()
                    ? R.drawable.bg_operation_success
                    : R.drawable.bg_operation_error);
            operationTitle.setText(displayText(result.getTitle()));
            operationTitle.setTextColor(getColor(result.isSuccess()
                    ? R.color.success_700
                    : R.color.danger_700));
            operationDetail.setText(displayText(result.getMessage()));
        }

        refreshDashboard();
    }

    private void showLocalError(RuntimeException exception) {
        operationInFlight = false;
        operationPanel.setVisibility(View.VISIBLE);
        operationPanel.setBackgroundResource(R.drawable.bg_operation_error);
        operationProgress.setVisibility(View.GONE);
        operationTitle.setText(R.string.operation_start_failed);
        operationTitle.setTextColor(getColor(R.color.danger_700));
        operationDetail.setText(displayText(exception.getMessage()));
        setButtonsEnabled();
    }

    private void applyBadge(TextView view, int labelResource, BadgeTone tone) {
        view.setText(labelResource);
        switch (tone) {
            case SUCCESS:
                view.setBackgroundResource(R.drawable.bg_badge_green);
                view.setTextColor(getColor(R.color.success_700));
                break;
            case WARNING:
                view.setBackgroundResource(R.drawable.bg_badge_amber);
                view.setTextColor(getColor(R.color.warning_800));
                break;
            case ERROR:
                view.setBackgroundResource(R.drawable.bg_badge_red);
                view.setTextColor(getColor(R.color.danger_700));
                break;
            case INFO:
            default:
                view.setBackgroundResource(R.drawable.bg_badge_blue);
                view.setTextColor(getColor(R.color.blue_700));
                break;
        }
    }

    private String displayText(String value) {
        return value == null || value.trim().isEmpty()
                ? getString(R.string.value_unavailable)
                : value;
    }

    private interface ControllerOperation {
        void start(DeviceCareController.Callback callback);
    }

    private enum BadgeTone {
        INFO,
        SUCCESS,
        WARNING,
        ERROR
    }
}
