package com.healthcare;

import com.healthcare.model.UserSession;
import javafx.animation.PauseTransition;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.input.InputEvent;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Logs the user out after about 10 minutes without any mouse or keyboard input: a
 * PauseTransition that is restarted by every input event, then UserSession.clear() and back to login.
 * (A forgotten screen with patient data on it is a privacy risk.)
 * Everything here runs on the FX thread only, so the static fields need no extra locking.
 */
final class IdleLogout {

    static final Duration LIMIT = Duration.minutes(10);

    private static PauseTransition timer;
    private static Stage armedStage;

    static {
        UserSession.addLogoutListener(IdleLogout::disarm);
    }

    private IdleLogout() { }

    static void arm(Stage stage) {
        Scene scene = stage.getScene();
        if (scene == null) {
            return;
        }
        if (timer == null) {
            timer = new PauseTransition(LIMIT);
            timer.setOnFinished(e -> expire());
        }
        armedStage = stage;

        if (!scene.getProperties().containsKey("idleFilter")) {
            scene.getProperties().put("idleFilter", Boolean.TRUE);
            scene.addEventFilter(InputEvent.ANY, e -> {
                if (UserSession.isLoggedIn() && timer != null) {
                    timer.playFromStart();
                }
            });
        }
        timer.playFromStart();
    }

    static void disarm() {
        if (timer != null) {
            timer.stop();
        }
    }

    private static void expire() {
        if (!UserSession.isLoggedIn() || armedStage == null) {
            return;
        }
        Stage stage = armedStage;
        UserSession.clear();                 // also cancels the notification polling
        new LoginView().show(stage);

        Alert info = new Alert(Alert.AlertType.INFORMATION);
        info.setTitle("Signed out");
        info.setHeaderText("You were signed out");
        info.setContentText("You were inactive for 10 minutes, so for your privacy MediCare signed you out.");
        info.initOwner(stage);
        info.show();
    }
}
