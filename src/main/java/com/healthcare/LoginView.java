package com.healthcare;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.Parent;
import javafx.stage.Stage;

public class LoginView extends BaseView {
    private static final com.healthcare.service.AuthService AUTH = new com.healthcare.service.AuthService();

    @Override
    protected String title() {
        return "MediCare - Login";
    }

    //returns the stylesheets used by the login screen
    @Override
    protected String[] stylesheets() {
        var css = getClass().getResource("/com/healthcare/styles.css");
        if (css == null) {
            css = getClass().getResource("/styles.css");
        }
        return css == null ? new String[0] : new String[]{css.toExternalForm()};
    }

    //builds the login screen
    @Override
    protected Parent build(Stage stage) {
        VBox leftPanel = new VBox();
        leftPanel.setAlignment(Pos.CENTER_LEFT);
        leftPanel.setPadding(new Insets(55));
        leftPanel.setPrefWidth(470);
        leftPanel.getStyleClass().add("login-left");

        HBox logoBox = new HBox(12);
        logoBox.setAlignment(Pos.CENTER_LEFT);

        StackPane logoShape = new StackPane();
        logoShape.getStyleClass().add("logo-shape");

        Rectangle vertical = new Rectangle(7, 28);
        Rectangle horizontal = new Rectangle(28, 7);

        vertical.setFill(Color.WHITE);
        horizontal.setFill(Color.WHITE);

        logoShape.getChildren().addAll(vertical, horizontal);

        Label logoText = new Label("MediCare");
        logoText.setFont(Font.font("Segoe UI", FontWeight.BOLD, 27));
        logoText.getStyleClass().add("logo-text");

        logoBox.getChildren().addAll(logoShape, logoText);

        Label heading = new Label("Your Health,\nOur Priority.");
        heading.setFont(Font.font("Segoe UI", FontWeight.BOLD, 42));
        heading.getStyleClass().add("left-heading");

        Label description = new Label(
                "A smarter way to manage appointments,\n" +
                        "medical records and healthcare services."
        );
        description.setFont(Font.font("Segoe UI", 16));
        description.getStyleClass().add("left-description");

        VBox features = new VBox(18);

        features.getChildren().add(
                createFeature("Easy appointment management")
        );

        features.getChildren().add(
                createFeature("Secure patient records")
        );

        features.getChildren().add(
                createFeature("Doctor schedule management")
        );

        Region leftSpacer = new Region();
        VBox.setVgrow(leftSpacer, Priority.ALWAYS);

        Label bottomText = new Label("Secure  •  Simple  •  Connected");
        bottomText.getStyleClass().add("left-bottom-text");

        leftPanel.getChildren().addAll(
                logoBox,
                new Region() {{
                    setPrefHeight(75);
                }},
                heading,
                new Region() {{
                    setPrefHeight(20);
                }},
                description,
                new Region() {{
                    setPrefHeight(35);
                }},
                features,
                leftSpacer,
                bottomText
        );

        StackPane rightPanel = new StackPane();
        rightPanel.setPadding(new Insets(40));
        rightPanel.getStyleClass().add("login-right");

        VBox loginCard = new VBox(15);
        loginCard.setMaxWidth(500);
        loginCard.setPrefWidth(500);
        loginCard.setPadding(new Insets(42, 48, 38, 48));
        loginCard.getStyleClass().add("login-card");

        Label welcome = new Label("Welcome Back");
        welcome.setFont(Font.font("Segoe UI", FontWeight.BOLD, 32));
        welcome.getStyleClass().add("welcome-title");

        Label subtitle = new Label(
                "Sign in to access your healthcare dashboard"
        );
        subtitle.getStyleClass().add("welcome-subtitle");

        Label emailLabel = new Label("Email Address");
        emailLabel.getStyleClass().add("field-label");

        TextField emailField = new TextField();
        emailField.setPromptText("Enter your email address");
        emailField.setPrefHeight(48);
        emailField.getStyleClass().add("login-field");

        Label passwordLabel = new Label("Password");
        passwordLabel.getStyleClass().add("field-label");

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Enter your password");
        passwordField.setPrefHeight(48);
        passwordField.getStyleClass().add("login-field");

        Label roleLabel = new Label("Login As");
        roleLabel.getStyleClass().add("field-label");

        ComboBox<String> roleComboBox = new ComboBox<>();
        roleComboBox.getItems().addAll(
                "Patient",
                "Doctor",
                "Admin"
        );
        roleComboBox.setValue("Patient");
        roleComboBox.setPrefHeight(48);
        roleComboBox.setMaxWidth(Double.MAX_VALUE);
        roleComboBox.getStyleClass().add("login-combo");

        CheckBox rememberMe = new CheckBox("Remember me");
        rememberMe.getStyleClass().add("remember-checkbox");

        Hyperlink forgotPassword = new Hyperlink("Forgot Password?");
        forgotPassword.getStyleClass().add("forgot-link");

        HBox optionsRow = new HBox();
        optionsRow.setAlignment(Pos.CENTER_LEFT);

        Region optionSpacer = new Region();
        HBox.setHgrow(optionSpacer, Priority.ALWAYS);

        optionsRow.getChildren().addAll(
                rememberMe,
                optionSpacer,
                forgotPassword
        );

        Button loginButton = new Button("Sign In");
        loginButton.setPrefHeight(50);
        loginButton.setMaxWidth(Double.MAX_VALUE);
        loginButton.getStyleClass().add("login-button");

        HBox signupRow = new HBox(5);
        signupRow.setAlignment(Pos.CENTER);

        Label accountText = new Label("Don't have an account?");
        accountText.getStyleClass().add("account-text");

        Hyperlink signupLink = new Hyperlink("Create Account");
        signupLink.getStyleClass().add("signup-link");

        signupRow.getChildren().addAll(
                accountText,
                signupLink
        );

        loginButton.setOnAction(event -> {
            String email = emailField.getText().trim();
            String password = passwordField.getText().trim();
            String role = roleComboBox.getValue();

            if (email.isEmpty()) {
                showError("Please enter your email address.");
                emailField.requestFocus();
                return;
            }

            if (password.isEmpty()) {
                showError("Please enter your password.");
                passwordField.requestFocus();
                return;
            }

            if (!email.contains("@")) {
                showError("Please enter a valid email address.");
                emailField.requestFocus();
                return;
            }

            AsyncRunner.run(
                    () -> AUTH.login(email, password, role),
                    user -> {
                        com.healthcare.model.UserSession.setCurrentUser(user);
                        passwordField.clear();

                        if (user.isMustChangePassword()) {
                            new ForcedPasswordChangeView(user).show(stage);
                        } else {
                            user.openDashboard(stage);
                        }
                    },
                    error -> {
                        if (error instanceof com.healthcare.exception.AuthenticationException) {
                            showError(error.getMessage());
                        } else {
                            showError("Database error: " + error.getMessage());
                        }
                    },
                    loginButton, emailField, passwordField, roleComboBox);
        });

        passwordField.setOnAction(event ->
                loginButton.fire()
        );

        forgotPassword.setOnAction(event ->
                new ForgotPasswordView(emailField.getText().trim()).show(stage));

        signupLink.setOnAction(event -> {
            RegistrationView registrationView = new RegistrationView();

            registrationView.show(stage);
        });

        loginCard.getChildren().addAll(
                welcome,
                subtitle,

                createSpacing(15),

                emailLabel,
                emailField,

                passwordLabel,
                PasswordToggle.wrap(passwordField),

                roleLabel,
                roleComboBox,

                optionsRow,

                createSpacing(5),

                loginButton,

                createSpacing(8),

                signupRow
        );

        rightPanel.getChildren().add(loginCard);

        HBox mainLayout = new HBox(
                leftPanel,
                rightPanel
        );

        HBox.setHgrow(rightPanel, Priority.ALWAYS);

        return mainLayout;
    }

    //creates one feature line for the side panel
    private HBox createFeature(String text) {
        Circle circle = new Circle(13);
        circle.getStyleClass().add("feature-circle");

        Label check = new Label("✓");
        check.getStyleClass().add("feature-check");

        StackPane icon = new StackPane(
                circle,
                check
        );

        Label label = new Label(text);
        label.getStyleClass().add("feature-text");

        HBox box = new HBox(
                12,
                icon,
                label
        );

        box.setAlignment(Pos.CENTER_LEFT);

        return box;
    }

    //creates an empty spacer of the given height
    private Region createSpacing(double height) {
        Region region = new Region();
        region.setPrefHeight(height);

        return region;
    }

    //shows an error message on the login screen
    private void showError(String message) {
        Alert alert = new Alert(
                Alert.AlertType.ERROR
        );

        alert.setTitle("Login Error");
        alert.setHeaderText("Unable to Sign In");
        alert.setContentText(message);

        alert.showAndWait();
    }
}
