package com.healthcare;

import com.healthcare.exception.AuthenticationException;
import com.healthcare.service.ResetService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Forgot password in three steps: 1) e-mail, 2) the 6-digit code, 3) the new password.
 * The code is issued by an administrator (User Management -> Generate Reset Code) and works
 * once, for 10 minutes. Step 1 always shows the same text whether the account exists or not,
 * so the screen cannot be used to discover which e-mails are registered.
 */
public class ForgotPasswordView extends BaseView {

    private final String presetEmail;
    private final ResetService resetService = new ResetService();

    public ForgotPasswordView(String presetEmail) {
        this.presetEmail = presetEmail == null ? "" : presetEmail;
    }

    @Override
    protected String title() {
        return "MediCare - Reset password";
    }

    @Override
    protected Parent build(Stage stage) {

        // ---------------- step 1: e-mail ----------------
        TextField emailField = new TextField(presetEmail);
        emailField.setPromptText("Registered email");
        Button toCode = new Button("Continue");
        VBox step1 = step("Step 1 of 3 - Your email",
                "Enter the email address of your account.", emailField, toCode);

        // ---------------- step 2: code ----------------
        TextField codeField = new TextField();
        codeField.setPromptText("6-digit code");
        Button toPassword = new Button("Continue");
        Label note = small("If an account exists for that email, an administrator can now issue you a "
                + "6-digit reset code (valid " + ResetService.CODE_MINUTES + " minutes, usable once). "
                + "Ask them for it and enter it here.");
        VBox step2 = step("Step 2 of 3 - Reset code", null, codeField, toPassword);
        step2.getChildren().add(1, note);

        // ---------------- step 3: new password ----------------
        PasswordField newPassword = new PasswordField();
        newPassword.setPromptText("New password (min 8 characters, letters and digits)");
        PasswordField confirm = new PasswordField();
        confirm.setPromptText("Confirm new password");
        Button reset = new Button("Reset password");
        VBox step3 = step("Step 3 of 3 - New password", null,
                PasswordToggle.wrap(newPassword), PasswordToggle.wrap(confirm), reset);

        Label message = new Label();
        message.setWrapText(true);
        message.setMaxWidth(380);

        Button back = new Button("Back to login");
        back.setOnAction(e -> new LoginView().show(stage));

        StackPane steps = new StackPane(step1, step2, step3);
        show(step1, step1, step2, step3);

        toCode.setOnAction(e -> {
            if (!emailField.getText().contains("@")) {
                error(message, "Please enter a valid email address.");
                return;
            }
            message.setText("");
            show(step2, step1, step2, step3);
        });

        toPassword.setOnAction(e -> {
            if (!codeField.getText().trim().matches("\\d{6}")) {
                error(message, "The code has 6 digits.");
                return;
            }
            message.setText("");
            show(step3, step1, step2, step3);
        });

        reset.setOnAction(e -> {
            String problem = com.healthcare.service.AuthService.checkPasswordRules(newPassword.getText());
            if (problem != null) {
                error(message, problem);
                return;
            }
            if (!newPassword.getText().equals(confirm.getText())) {
                error(message, "The two passwords do not match.");
                return;
            }
            String mail = emailField.getText().trim();
            String code = codeField.getText().trim();
            String password = newPassword.getText();

            AsyncRunner.runJob(
                    () -> resetService.resetPassword(mail, code, password),
                    () -> {
                        javafx.scene.control.Alert ok =
                                new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.INFORMATION);
                        ok.setTitle("Password Reset");
                        ok.setHeaderText("Password changed");
                        ok.setContentText("You can now log in with your new password.");
                        ok.showAndWait();
                        new LoginView().show(stage);
                    },
                    ex -> {
                        if (ex instanceof AuthenticationException) {
                            error(message, ex.getMessage());
                            show(step2, step1, step2, step3);      // let the user type the code again
                        } else {
                            error(message, "Database error: " + ex.getMessage());
                        }
                    },
                    reset);
        });

        VBox card = new VBox(16, steps, message, back);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(30));
        card.setMaxWidth(440);
        card.setStyle("-fx-background-color: white; -fx-background-radius: 14;"
                + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.12), 18, 0, 0, 4);");

        StackPane root = new StackPane(card);
        root.setStyle("-fx-background-color: #F4F8FC;");
        return root;
    }

    private static VBox step(String heading, String text, javafx.scene.Node... nodes) {
        Label title = new Label(heading);
        title.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #0F2A47;");
        VBox box = new VBox(12, title);
        if (text != null) {
            box.getChildren().add(small(text));
        }
        box.getChildren().addAll(nodes);
        return box;
    }

    private static Label small(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setMaxWidth(380);
        label.setStyle("-fx-text-fill: #64748B; -fx-font-size: 13px;");
        return label;
    }

    private static void show(VBox visible, VBox... all) {
        for (VBox box : all) {
            box.setVisible(box == visible);
            box.setManaged(box == visible);
        }
    }

    private static void error(Label label, String text) {
        label.setText(text);
        label.setStyle("-fx-text-fill: #B91C1C; -fx-font-size: 13px;");
    }
}
