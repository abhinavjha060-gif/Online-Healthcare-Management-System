package com.healthcare;

import com.healthcare.service.DoctorService;
import com.healthcare.model.PatientAppointment;
import com.healthcare.model.UserSession;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.Parent;
import javafx.stage.Stage;

public class DoctorAppointmentsView extends BaseView {
    private final DoctorService service = new DoctorService();
    private java.util.List<com.healthcare.model.PatientAppointment> initialRows = new java.util.ArrayList<>();

    @Override
    protected AsyncRunner.Job loader() {
        return () -> initialRows = service.appointmentsOf(UserSession.getUserId());
    }

    @Override
    protected String title() {
        return "MediCare - Doctor Appointments";
    }

    //builds the doctor appointments screen
    @Override
    protected Parent build(Stage stage) {
        Label title = new Label("My Appointments");

        title.setFont(
                Font.font("Arial", FontWeight.BOLD, 26)
        );

        title.setTextFill(
                Color.web("#1E3A5F")
        );

        Label subtitle = new Label(
                "View and manage your patient appointments."
        );

        subtitle.setTextFill(
                Color.web("#607D8B")
        );

        TableView<PatientAppointment> table = new TableView<>();

        table.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY
        );

        TableColumn<PatientAppointment, String> patientColumn =
                new TableColumn<>("Patient");

        patientColumn.setCellValueFactory(
                data -> new SimpleStringProperty(
                        data.getValue().getPatientName()
                )
        );

        TableColumn<PatientAppointment, String> dateColumn =
                new TableColumn<>("Date");

        dateColumn.setCellValueFactory(
                data -> new SimpleStringProperty(
                        data.getValue().getDateDisplay()
                )
        );

        TableColumn<PatientAppointment, String> timeColumn =
                new TableColumn<>("Time");

        timeColumn.setCellValueFactory(
                data -> new SimpleStringProperty(
                        data.getValue().getTimeDisplay()
                )
        );

        TableColumn<PatientAppointment, String> reasonColumn =
                new TableColumn<>("Reason");

        reasonColumn.setCellValueFactory(
                data -> new SimpleStringProperty(
                        data.getValue().getReason()
                )
        );

        TableColumn<PatientAppointment, String> statusColumn =
                new TableColumn<>("Status");

        statusColumn.setCellValueFactory(
                data -> new SimpleStringProperty(
                        data.getValue().getStatus()
                )
        );

        table.getColumns().addAll(
                patientColumn,
                dateColumn,
                timeColumn,
                reasonColumn,
                statusColumn
        );

        table.setPrefHeight(350);

        Button confirmButton =
                new Button("Confirm Appointment");

        Button completeButton =
                new Button("Complete Visit");

        Button cancelButton =
                new Button("Cancel Appointment");

        Button backButton =
                new Button("← Back to Dashboard");

        Label message = new Label();

        message.setFont(
                Font.font("Arial", FontWeight.BOLD, 13)
        );

        table.setItems(FXCollections.observableArrayList(initialRows));

        Runnable reload = () -> AsyncRunner.run(
                () -> service.appointmentsOf(UserSession.getUserId()),
                rows -> table.setItems(FXCollections.observableArrayList(rows)),
                error -> showMessage(message, "Database error: " + error.getMessage(), false));

        confirmButton.setOnAction(event -> {
            PatientAppointment selected =
                    table.getSelectionModel().getSelectedItem();

            if (selected == null) {
                showMessage(message, "Please select an appointment.", false);
                return;
            }

            AsyncRunner.run(
                    () -> service.confirm(selected.getAppointmentId(), UserSession.getUserId()),
                    done -> {
                        if (done) {
                            showMessage(message,
                                    "Appointment confirmed for " + selected.getPatientName() + ".", true);
                        } else {
                            showMessage(message, "Only Pending appointments can be confirmed.", false);
                        }
                        reload.run();
                    },
                    error -> showMessage(message, "Database error: " + error.getMessage(), false),
                    confirmButton);
        });

        completeButton.setOnAction(event -> {
            PatientAppointment selected =
                    table.getSelectionModel().getSelectedItem();

            if (selected == null) {
                showMessage(message, "Please select an appointment.", false);
                return;
            }

            if (!selected.getStatus().equals("Confirmed")) {
                showMessage(message,
                        "Confirm the appointment first, then complete it.", false);
                return;
            }

            Dialog<ButtonType> dialog = new Dialog<>();

            dialog.setTitle("Complete Visit");
            dialog.setHeaderText(
                    "Medical record for " + selected.getPatientName()
            );

            TextField diagnosisField = new TextField();
            diagnosisField.setPromptText("Diagnosis (required)");

            TextArea prescriptionArea = new TextArea();
            prescriptionArea.setPromptText("Prescription / advice");
            prescriptionArea.setPrefRowCount(4);
            prescriptionArea.setWrapText(true);

            VBox form = new VBox(10);
            form.setPadding(new Insets(10));
            form.getChildren().addAll(
                    new Label("Diagnosis"),
                    diagnosisField,
                    new Label("Prescription"),
                    prescriptionArea
            );

            dialog.getDialogPane().setContent(form);
            dialog.getDialogPane().getButtonTypes().addAll(
                    ButtonType.OK,
                    ButtonType.CANCEL
            );

            dialog.showAndWait().ifPresent(response -> {
                if (response != ButtonType.OK) {
                    return;
                }

                String diagnosis = diagnosisField.getText().trim();

                if (diagnosis.isEmpty()) {
                    showMessage(message, "Diagnosis is required.", false);
                    return;
                }

                String prescription = prescriptionArea.getText().trim();

                AsyncRunner.run(
                        () -> service.complete(selected.getAppointmentId(), UserSession.getUserId(),
                                selected.getPatientId(), diagnosis, prescription),
                        done -> {
                            if (done) {
                                showMessage(message, "Visit completed and medical record saved.", true);
                            } else {
                                showMessage(message, "Only Confirmed appointments can be completed.", false);
                            }
                            reload.run();
                        },
                        error -> showMessage(message, "Database error: " + error.getMessage(), false),
                        completeButton);
            });
        });

        cancelButton.setOnAction(event -> {
            PatientAppointment selected =
                    table.getSelectionModel().getSelectedItem();

            if (selected == null) {
                showMessage(message, "Please select an appointment.", false);
                return;
            }

            AsyncRunner.run(
                    () -> service.cancel(selected.getAppointmentId(), UserSession.getUserId()),
                    done -> {
                        if (done) {
                            showMessage(message, "Appointment cancelled.", true);
                        } else {
                            showMessage(message, "Only Pending or Confirmed appointments can be cancelled.", false);
                        }
                        reload.run();
                    },
                    error -> showMessage(message, "Database error: " + error.getMessage(), false),
                    cancelButton);
        });

        backButton.setOnAction(event -> {
            DoctorDashboard dashboard =
                    new DoctorDashboard();

            dashboard.show(stage);
        });

        HBox buttons = new HBox(15);

        buttons.setAlignment(Pos.CENTER_LEFT);

        buttons.getChildren().addAll(
                confirmButton,
                completeButton,
                cancelButton,
                backButton
        );

        VBox card = new VBox(20);

        card.setPadding(
                new Insets(30)
        );

        card.setStyle(
                "-fx-background-color: white;" +
                        "-fx-background-radius: 12px;" +
                        "-fx-border-color: #E0E0E0;" +
                        "-fx-border-radius: 12px;"
        );

        card.getChildren().addAll(
                title,
                subtitle,
                table,
                buttons,
                message
        );

        StackPane root = new StackPane();

        root.setPadding(
                new Insets(30)
        );

        root.setStyle(
                "-fx-background-color: #F7FAFC;"
        );

        root.getChildren().add(card);

        return root;
    }

    //shows a success or error message in a label
    private void showMessage(Label label, String text, boolean success) {
        label.setText(text);

        label.setTextFill(
                success ? Color.web("#2E7D32") : Color.RED
        );
    }
}
