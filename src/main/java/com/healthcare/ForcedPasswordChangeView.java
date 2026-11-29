package com.healthcare;

import com.healthcare.exception.AuthenticationException;
import com.healthcare.model.User;
import com.healthcare.model.UserSession;
import com.healthcare.service.AuthService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Shown right after the first login of an account that was created by an administrator: the
 * temporary password must be replaced before anything else can be used.
 */
public class ForcedPasswordChangeView extends BaseView {

    private final User user;
    private final AuthService auth = new AuthService();

    public ForcedPasswordChangeView(User user) {
        this.user = user;
    }

    @Override
    protected String title() {
        return "MediCare - Choose a new password";
    }

    @Override
    protected Parent build(Stage stage) {

        Label heading = new Label("Choose a new password");
        heading.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: #0F2A47;");

        Label info = new Label("Your account uses a temporary password. Please choose your own "
                + "password (at least " + AuthService.MIN_PASSWORD_LENGTH + " characters, letters and digits) to continue.");
        info.setWrapText(true);
        info.setMaxWidth(380);
        info.setStyle("-fx-text-fill: #64748B; -fx-font-size: 13px;");

        PasswordField newPassword = new PasswordField();
        newPassword.setPromptText("New password");
        PasswordField confirm = new PasswordField();
        confirm.setPromptText("Confirm new password");

        Label message = new Label();
        message.setWrapText(true);
        message.setMaxWidth(380);
        message.setStyle("-fx-text-fill: #B91C1C;");

        Button save = new Button("Save and continue");
        save.setDefaultButton(true);
        Button cancel = new Button("Log out");

        save.setOnAction(e -> {
            String problem = AuthService.checkPasswordRules(newPassword.getText());
            if (problem != null) {
                message.setText(problem);
                return;
            }
            if (!newPassword.getText().equals(confirm.getText())) {
                message.setText("The two passwords do not match.");
                return;
            }
            String password = newPassword.getText();
            AsyncRunner.runJob(
                    () -> auth.completeForcedChange(user, password),
                    () -> user.openDashboard(stage),
                    error -> message.setText(error instanceof AuthenticationException
                            ? error.getMessage() : "Database error: " + error.getMessage()),
                    save, newPassword, confirm);
        });

        cancel.setOnAction(e -> {
            UserSession.clear();
            new LoginView().show(stage);
        });

        VBox card = new VBox(14, heading, info, PasswordToggle.wrap(newPassword),
                PasswordToggle.wrap(confirm), message, save, cancel);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(30));
        card.setMaxWidth(440);
        card.setStyle("-fx-background-color: white; -fx-background-radius: 14;"
                + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.12), 18, 0, 0, 4);");

        StackPane root = new StackPane(card);
        root.setStyle("-fx-background-color: #F4F8FC;");
        return root;
    }
}
