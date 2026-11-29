package com.healthcare;

import com.healthcare.dao.UserAdminDAO;
import com.healthcare.service.AdminService;
import com.healthcare.model.UserSession;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.Parent;
import javafx.stage.Stage;

public class UserManagementView extends BaseView {

    private final AdminService service = new AdminService();
    private java.util.List<UserAdminDAO.UserRow> initialRows = new java.util.ArrayList<>();

    @Override
    protected AsyncRunner.Job loader() {
        return () -> initialRows = service.allUsers();
    }

    @Override
    protected String title() {
        return "User Management - Online Healthcare";
    }

    @Override
    protected Parent build(Stage stage) {

        // =========================
        // TITLE
        // =========================

        Label title = new Label("User Management");
        title.setStyle("-fx-font-size: 26px; -fx-font-weight: bold;");

        Label subtitle = new Label(
                "Manage patients, doctors and administrators."
        );
        subtitle.setStyle("-fx-text-fill: #666666;");

        VBox heading = new VBox(5, title, subtitle);

        // =========================
        // USER TABLE
        // =========================

        TableView<UserAdminDAO.UserRow> table = new TableView<>();

        table.getColumns().add(column("Name", 180, u -> u.name));
        table.getColumns().add(column("Email", 250, u -> u.email));
        table.getColumns().add(column("Role", 110, u -> u.role));
        table.getColumns().add(column("Status", 110, u -> u.status));

        table.setPrefHeight(300);

        // =========================
        // INPUT FIELDS
        // =========================

        Label nameLabel = new Label("Name");

        TextField nameField = new TextField();
        nameField.setPromptText("Enter name");

        Label emailLabel = new Label("Email");

        TextField emailField = new TextField();
        emailField.setPromptText("Enter email");

        Label roleLabel = new Label("Role");

        ComboBox<String> roleBox = new ComboBox<>();
        roleBox.getItems().addAll(
                "Patient",
                "Doctor",
                "Admin"
        );
        roleBox.setPromptText("Select role");
        roleBox.setPrefWidth(150);

        Label specialityLabel = new Label("Speciality (doctors)");

        ComboBox<String> specialityBox = new ComboBox<>();
        specialityBox.getItems().addAll(
                "General Physician",
                "Cardiologist",
                "Dermatologist",
                "Pediatrician",
                "Orthopedic",
                "Neurologist"
        );
        specialityBox.setPromptText("Select speciality");
        specialityBox.setPrefWidth(170);
        specialityBox.setDisable(true);

        // speciality is only needed when the role is Doctor
        roleBox.valueProperty().addListener(
                (observable, oldValue, newValue) ->
                        specialityBox.setDisable(!"Doctor".equals(newValue))
        );

        VBox nameBox = new VBox(5, nameLabel, nameField);
        VBox emailBox = new VBox(5, emailLabel, emailField);
        VBox roleBoxContainer = new VBox(5, roleLabel, roleBox);
        VBox specialityContainer = new VBox(5, specialityLabel, specialityBox);

        HBox form = new HBox(
                15,
                nameBox,
                emailBox,
                roleBoxContainer,
                specialityContainer
        );

        Label hint = new Label(
                "New users get a random temporary password that is shown once and must be changed at the first login."
        );
        hint.setStyle("-fx-text-fill: #666666; -fx-font-size: 12px;");

        // =========================
        // BUTTONS
        // =========================

        Button addButton = new Button("Add User");
        Button updateButton = new Button("Update User");
        Button statusButton = new Button("Activate / Deactivate");
        Button deleteButton = new Button("Delete User");
        Button clearButton = new Button("Clear");
        Button resetCodeButton = new Button("Generate Reset Code");
        resetCodeButton.setPrefWidth(170);

        addButton.setPrefWidth(110);
        updateButton.setPrefWidth(110);
        statusButton.setPrefWidth(160);
        deleteButton.setPrefWidth(110);
        clearButton.setPrefWidth(90);

        HBox buttons = new HBox(
                10,
                addButton,
                updateButton,
                statusButton,
                deleteButton,
                resetCodeButton,
                clearButton
        );

        // =========================
        // LOAD FROM DATABASE
        // =========================

        table.setItems(FXCollections.observableArrayList(initialRows));

        Runnable reload = () -> AsyncRunner.run(
                service::allUsers,
                rows -> table.setItems(FXCollections.observableArrayList(rows)),
                error -> showAlert(Alert.AlertType.ERROR, "Database error: " + error.getMessage()));

        // =========================
        // TABLE SELECTION
        // =========================

        table.getSelectionModel().selectedItemProperty().addListener(
                (observable, oldUser, selectedUser) -> {

                    if (selectedUser != null) {

                        nameField.setText(selectedUser.name);
                        emailField.setText(selectedUser.email);
                        roleBox.setValue(selectedUser.role);
                    }
                }
        );

        // =========================
        // ADD USER
        // =========================

        addButton.setOnAction(event -> {

            String name = nameField.getText().trim();
            String email = emailField.getText().trim();
            String role = roleBox.getValue();

            if (name.isEmpty() || email.isEmpty() || role == null) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "Please fill name, email and role."
                );

                return;
            }

            if (!email.contains("@") || !email.contains(".")) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "Please enter a valid email address."
                );

                return;
            }

            if (role.equals("Doctor") && specialityBox.getValue() == null) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "Please select the doctor's speciality."
                );

                return;
            }

            String speciality = specialityBox.getValue();
            AsyncRunner.run(
                    () -> service.addUser(UserSession.getCurrentUser(), name, email, role, speciality),
                    created -> {
                        if (created.result == UserAdminDAO.Result.EMAIL_EXISTS) {
                            showAlert(Alert.AlertType.WARNING, "This email is already registered.");
                            return;
                        }
                        showAlert(Alert.AlertType.INFORMATION,
                                "User added successfully!\n\nTemporary password (shown only once):\n"
                                        + created.temporaryPassword
                                        + "\n\nThe user must change it at the first login.");
                        clearFields(nameField, emailField, roleBox, specialityBox);
                        reload.run();
                    },
                    error -> showAlert(Alert.AlertType.ERROR, "Database error: " + error.getMessage()),
                    addButton);
        });

        // =========================
        // UPDATE USER
        // =========================

        updateButton.setOnAction(event -> {

            UserAdminDAO.UserRow selectedUser =
                    table.getSelectionModel().getSelectedItem();

            if (selectedUser == null) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "Please select a user first."
                );

                return;
            }

            String name = nameField.getText().trim();
            String email = emailField.getText().trim();

            if (name.isEmpty() || email.isEmpty()
                    || !email.contains("@") || !email.contains(".")) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "Please enter a name and a valid email."
                );

                return;
            }

            if (roleBox.getValue() != null
                    && !roleBox.getValue().equals(selectedUser.role)) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "The role of an existing user cannot be changed."
                );

                roleBox.setValue(selectedUser.role);
                return;
            }

            AsyncRunner.run(
                    () -> service.updateUser(selectedUser.id, name, email),
                    result -> {
                        if (result == UserAdminDAO.Result.EMAIL_EXISTS) {
                            showAlert(Alert.AlertType.WARNING, "This email is already used by another user.");
                            return;
                        }
                        showAlert(Alert.AlertType.INFORMATION, "User updated successfully!");
                        reload.run();
                    },
                    error -> showAlert(Alert.AlertType.ERROR, "Database error: " + error.getMessage()),
                    updateButton);
        });

        // =========================
        // ACTIVATE / DEACTIVATE
        // =========================

        statusButton.setOnAction(event -> {

            UserAdminDAO.UserRow selectedUser =
                    table.getSelectionModel().getSelectedItem();

            if (selectedUser == null) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "Please select a user first."
                );

                return;
            }

            if (selectedUser.id == UserSession.getUserId()) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "You cannot deactivate your own account."
                );

                return;
            }

            String newStatus =
                    selectedUser.status.equals("Active")
                            ? "Inactive"
                            : "Active";

            AsyncRunner.run(
                    () -> service.setStatus(selectedUser.id, newStatus),
                    done -> {
                        showAlert(Alert.AlertType.INFORMATION, selectedUser.name + " is now " + newStatus + ".");
                        reload.run();
                    },
                    error -> showAlert(Alert.AlertType.ERROR, "Database error: " + error.getMessage()),
                    statusButton);
        });

        // =========================
        // DELETE USER
        // =========================

        deleteButton.setOnAction(event -> {

            UserAdminDAO.UserRow selectedUser =
                    table.getSelectionModel().getSelectedItem();

            if (selectedUser == null) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "Please select a user first."
                );

                return;
            }

            if (selectedUser.id == UserSession.getUserId()) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "You cannot delete your own account."
                );

                return;
            }

            Alert confirmation = new Alert(
                    Alert.AlertType.CONFIRMATION
            );

            confirmation.setTitle("Delete User");
            confirmation.setHeaderText(
                    "Delete " + selectedUser.name + "?"
            );
            confirmation.setContentText(
                    "This also deletes their appointments, medical "
                            + "records and feedback.\n"
                            + "To only block the login, use "
                            + "Activate / Deactivate instead."
            );

            confirmation.showAndWait().ifPresent(response -> {

                if (response != ButtonType.OK) {
                    return;
                }

                AsyncRunner.run(
                        () -> service.deleteUser(selectedUser.id),
                        done -> {
                            showAlert(Alert.AlertType.INFORMATION, "User deleted successfully!");
                            clearFields(nameField, emailField, roleBox, specialityBox);
                            reload.run();
                        },
                        error -> showAlert(Alert.AlertType.ERROR, "Database error: " + error.getMessage()),
                        deleteButton);
            });
        });

        // =========================
        // GENERATE RESET CODE (delivery of the password reset code, see README)
        // =========================

        resetCodeButton.setOnAction(event -> {
            UserAdminDAO.UserRow selectedUser = table.getSelectionModel().getSelectedItem();
            if (selectedUser == null) {
                showAlert(Alert.AlertType.WARNING, "Please select a user first.");
                return;
            }
            AsyncRunner.run(
                    () -> service.generateResetCode(UserSession.getCurrentUser(), selectedUser.id),
                    code -> showAlert(Alert.AlertType.INFORMATION,
                            "Reset code for " + selectedUser.name + ":\n\n" + code
                                    + "\n\nValid for " + com.healthcare.service.ResetService.CODE_MINUTES
                                    + " minutes, works once. Tell it to the user personally; they enter it on the "
                                    + "\"Forgot password\" screen."),
                    error -> showAlert(Alert.AlertType.ERROR, error.getMessage()),
                    resetCodeButton);
        });

        // =========================
        // CLEAR
        // =========================

        clearButton.setOnAction(event -> {

            clearFields(nameField, emailField, roleBox, specialityBox);

            table.getSelectionModel().clearSelection();
        });

        // =========================
        // BACK BUTTON
        // =========================

        Button backButton =
                new Button("← Back to Dashboard");

        backButton.setOnAction(event -> {

            AdminDashboard dashboard =
                    new AdminDashboard();

            dashboard.show(stage);
        });

        // =========================
        // MAIN CONTENT
        // =========================

        VBox content = new VBox(
                20,
                heading,
                table,
                form,
                hint,
                buttons,
                backButton
        );

        content.setPadding(new Insets(30));

        ScrollPane scrollPane =
                new ScrollPane(content);

        scrollPane.setFitToWidth(true);

        BorderPane root =
                new BorderPane(scrollPane);

        return root;
    }

    // =========================
    // TABLE COLUMN HELPER
    // =========================

    private TableColumn<UserAdminDAO.UserRow, String> column(
            String heading,
            double width,
            java.util.function.Function<UserAdminDAO.UserRow, String> getter
    ) {

        TableColumn<UserAdminDAO.UserRow, String> column =
                new TableColumn<>(heading);

        column.setPrefWidth(width);

        column.setCellValueFactory(
                data -> new SimpleStringProperty(
                        getter.apply(data.getValue())
                )
        );

        return column;
    }

    // =========================
    // CLEAR FIELDS METHOD
    // =========================

    private void clearFields(
            TextField nameField,
            TextField emailField,
            ComboBox<String> roleBox,
            ComboBox<String> specialityBox
    ) {

        nameField.clear();
        emailField.clear();
        roleBox.setValue(null);
        specialityBox.setValue(null);
    }

    // =========================
    // ALERT METHOD
    // =========================

    private void showAlert(
            Alert.AlertType type,
            String message
    ) {

        Alert alert = new Alert(type);

        alert.setTitle("User Management");
        alert.setHeaderText(null);
        alert.setContentText(message);

        alert.showAndWait();
    }
}
