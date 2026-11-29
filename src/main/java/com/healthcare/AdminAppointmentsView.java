package com.healthcare;

import com.healthcare.dao.AdminAppointmentDAO;
import com.healthcare.model.UserSession;
import com.healthcare.service.AdminService;
import com.healthcare.model.AppointmentRow;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.Parent;
import javafx.stage.Stage;

public class AdminAppointmentsView extends BaseView {

    private final AdminService service = new AdminService();
    private java.util.List<AppointmentRow> initialRows = new java.util.ArrayList<>();

    @Override
    protected AsyncRunner.Job loader() {
        return () -> initialRows = service.allAppointments();
    }

    @Override
    protected String title() {
        return "Appointment Management - Online Healthcare";
    }

    @Override
    protected Parent build(Stage stage) {

        // =========================
        // TITLE
        // =========================

        Label title = new Label("Appointment Management");
        title.setStyle("-fx-font-size: 26px; -fx-font-weight: bold;");

        Label subtitle = new Label(
                "View and manage all patient appointments."
        );
        subtitle.setStyle("-fx-text-fill: #666666;");

        VBox heading = new VBox(5, title, subtitle);

        // =========================
        // APPOINTMENT TABLE
        // =========================

        TableView<AppointmentRow> table = new TableView<>();

        table.getColumns().add(
                column("Patient", 160, row -> row.getPatientName())
        );
        table.getColumns().add(
                column("Doctor", 160, row -> row.getDoctorName())
        );
        table.getColumns().add(
                column("Date", 120, row -> row.getDateDisplay())
        );
        table.getColumns().add(
                column("Time", 120, row -> row.getTimeDisplay())
        );
        table.getColumns().add(
                column("Status", 140, row -> row.getStatus())
        );

        table.setPrefHeight(350);

        // =========================
        // LOAD FROM DATABASE
        // =========================

        table.setItems(FXCollections.observableArrayList(initialRows));

        Runnable reload = () -> AsyncRunner.run(
                service::allAppointments,
                rows -> table.setItems(FXCollections.observableArrayList(rows)),
                error -> showAlert(Alert.AlertType.ERROR, "Database error: " + error.getMessage()));

        // =========================
        // BUTTONS
        // =========================

        Button scheduleButton =
                new Button("Schedule Appointment");

        Button rescheduleButton =
                new Button("Reschedule Appointment");

        Button confirmButton =
                new Button("Confirm Appointment");

        Button cancelButton =
                new Button("Cancel Appointment");

        Button deleteButton =
                new Button("Delete Appointment");

        scheduleButton.setPrefWidth(170);
        rescheduleButton.setPrefWidth(170);
        confirmButton.setPrefWidth(170);
        cancelButton.setPrefWidth(170);
        deleteButton.setPrefWidth(170);

        HBox buttons = new HBox(
                10,
                scheduleButton,
                rescheduleButton,
                confirmButton,
                cancelButton,
                deleteButton
        );

        // =========================
        // SCHEDULE (admin books for a patient)
        // =========================

        scheduleButton.setOnAction(event -> AsyncRunner.run(
                () -> new Object[]{service.patients(), service.doctors()},
                data -> {
                    @SuppressWarnings("unchecked")
                    java.util.List<AdminAppointmentDAO.PatientItem> patients =
                            (java.util.List<AdminAppointmentDAO.PatientItem>) data[0];
                    @SuppressWarnings("unchecked")
                    java.util.List<com.healthcare.model.DoctorInfo> doctors =
                            (java.util.List<com.healthcare.model.DoctorInfo>) data[1];
                    openScheduleDialog(patients, doctors, reload);
                },
                error -> showAlert(Alert.AlertType.ERROR, "Database error: " + error.getMessage()),
                scheduleButton));

        // =========================
        // RESCHEDULE
        // =========================

        rescheduleButton.setOnAction(event -> {

            AppointmentRow selected = table.getSelectionModel().getSelectedItem();

            if (selected == null) {
                showAlert(Alert.AlertType.WARNING, "Please select an appointment first.");
                return;
            }

            {
                Dialog<ButtonType> dialog = new Dialog<>();
                dialog.setTitle("Reschedule Appointment");
                dialog.setHeaderText(selected.getPatientName() + " with "
                        + selected.getDoctorName() + " (currently "
                        + selected.getDateDisplay() + " " + selected.getTimeDisplay() + ")");

                DatePicker datePicker = new DatePicker(java.time.LocalDate.now());
                disablePastDates(datePicker);

                ComboBox<String> timeBox = new ComboBox<>();
                timeBox.setPrefWidth(300);

                datePicker.setOnAction(e -> refreshSlots(
                        timeBox, selected.getDoctorId(), datePicker, false));
                // open on the first day that has a free time
                refreshSlots(timeBox, selected.getDoctorId(), datePicker, true);

                GridPane grid = new GridPane();
                grid.setHgap(10);
                grid.setVgap(10);
                grid.setPadding(new Insets(15));
                grid.addRow(0, new Label("New date"), datePicker);
                grid.addRow(1, new Label("New time"), timeBox);

                dialog.getDialogPane().setContent(grid);
                dialog.getDialogPane().getButtonTypes()
                        .addAll(ButtonType.OK, ButtonType.CANCEL);

                if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
                    return;
                }

                if (datePicker.getValue() == null || timeBox.getValue() == null) {
                    showAlert(Alert.AlertType.WARNING, "Please choose a new date and time.");
                    return;
                }

                java.time.LocalDate newDate = datePicker.getValue();
                java.time.LocalTime newTime = parseTime(timeBox.getValue());

                AsyncRunner.run(
                        () -> service.reschedule(selected.getAppointmentId(), newDate, newTime),
                        problem -> {
                            if (problem != null) {
                                showAlert(Alert.AlertType.WARNING, problem);
                            } else {
                                showAlert(Alert.AlertType.INFORMATION, "Appointment rescheduled successfully!");
                                reload.run();
                            }
                        },
                        error -> showAlert(Alert.AlertType.ERROR, "Database error: " + error.getMessage()),
                        rescheduleButton);
            }
        });

        // =========================
        // CONFIRM
        // =========================

        confirmButton.setOnAction(event -> {

            AppointmentRow selected =
                    table.getSelectionModel().getSelectedItem();

            if (selected == null) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "Please select an appointment first."
                );

                return;
            }

            AsyncRunner.run(
                    () -> service.confirm(selected.getAppointmentId()),
                    done -> {
                        if (done) {
                            showAlert(Alert.AlertType.INFORMATION, "Appointment confirmed successfully!");
                        } else {
                            showAlert(Alert.AlertType.WARNING, "Only Pending appointments can be confirmed.");
                        }
                        reload.run();
                    },
                    error -> showAlert(Alert.AlertType.ERROR, "Database error: " + error.getMessage()),
                    confirmButton);
        });

        // =========================
        // CANCEL
        // =========================

        cancelButton.setOnAction(event -> {

            AppointmentRow selected =
                    table.getSelectionModel().getSelectedItem();

            if (selected == null) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "Please select an appointment first."
                );

                return;
            }

            AsyncRunner.run(
                    () -> service.cancel(selected.getAppointmentId()),
                    done -> {
                        if (done) {
                            showAlert(Alert.AlertType.INFORMATION, "Appointment cancelled successfully!");
                        } else {
                            showAlert(Alert.AlertType.WARNING, "Only Pending or Confirmed appointments can be cancelled.");
                        }
                        reload.run();
                    },
                    error -> showAlert(Alert.AlertType.ERROR, "Database error: " + error.getMessage()),
                    cancelButton);
        });

        // =========================
        // DELETE
        // =========================

        deleteButton.setOnAction(event -> {

            AppointmentRow selected =
                    table.getSelectionModel().getSelectedItem();

            if (selected == null) {

                showAlert(
                        Alert.AlertType.WARNING,
                        "Please select an appointment first."
                );

                return;
            }

            Alert confirmation =
                    new Alert(Alert.AlertType.CONFIRMATION);

            confirmation.setTitle("Delete Appointment");
            confirmation.setHeaderText(
                    "Delete selected appointment?"
            );

            confirmation.setContentText(
                    selected.getPatientName()
                            + " - "
                            + selected.getDateDisplay()
            );

            confirmation.showAndWait().ifPresent(response -> {

                if (response != ButtonType.OK) {
                    return;
                }

                AsyncRunner.run(
                        () -> service.deleteAppointment(selected.getAppointmentId()),
                        done -> {
                            showAlert(Alert.AlertType.INFORMATION, "Appointment deleted successfully!");
                            reload.run();
                        },
                        error -> showAlert(Alert.AlertType.ERROR, "Database error: " + error.getMessage()),
                        deleteButton);
            });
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


    /** Builds the "Schedule Appointment" dialog from data that was already loaded in the background. */
    private void openScheduleDialog(java.util.List<AdminAppointmentDAO.PatientItem> patients,
                                    java.util.List<com.healthcare.model.DoctorInfo> doctors,
                                    Runnable reload) {
                if (patients.isEmpty() || doctors.isEmpty()) {
                    showAlert(Alert.AlertType.WARNING,
                            "There must be at least one active patient and one active doctor.");
                    return;
                }

                Dialog<ButtonType> dialog = new Dialog<>();
                dialog.setTitle("Schedule Appointment");
                dialog.setHeaderText("Book an appointment for a patient");

                ComboBox<String> patientBox = new ComboBox<>();
                java.util.Map<String, Integer> patientIds = new java.util.LinkedHashMap<>();
                for (AdminAppointmentDAO.PatientItem p : patients) {
                    String label = p.name + " (P" + String.format("%04d", p.id) + ")";
                    patientIds.put(label, p.id);
                    patientBox.getItems().add(label);
                }

                ComboBox<String> doctorBox = new ComboBox<>();
                java.util.Map<String, Integer> doctorIds = new java.util.LinkedHashMap<>();
                for (com.healthcare.model.DoctorInfo d : doctors) {
                    doctorIds.put(d.getLabel(), d.getDoctorId());
                    doctorBox.getItems().add(d.getLabel());
                }

                DatePicker datePicker = new DatePicker(java.time.LocalDate.now());
                disablePastDates(datePicker);

                ComboBox<String> timeBox = new ComboBox<>();
                timeBox.setPromptText("Select a doctor first");
                timeBox.setPrefWidth(300);
                patientBox.setPrefWidth(300);
                patientBox.setPromptText("Select a patient");
                doctorBox.setPrefWidth(300);
                doctorBox.setPromptText("Select a doctor");

                TextField reasonField = new TextField();
                reasonField.setPromptText("Reason for visit");

                // choosing a doctor jumps to the first day that really has free times
                doctorBox.setOnAction(e -> refreshSlots(
                        timeBox, doctorIds.get(doctorBox.getValue()), datePicker, true));
                // choosing a date only reloads the times of that day
                datePicker.setOnAction(e -> refreshSlots(
                        timeBox, doctorIds.get(doctorBox.getValue()), datePicker, false));

                GridPane grid = new GridPane();
                grid.setHgap(10);
                grid.setVgap(10);
                grid.setPadding(new Insets(15));
                grid.addRow(0, new Label("Patient"), patientBox);
                grid.addRow(1, new Label("Doctor"), doctorBox);
                grid.addRow(2, new Label("Date"), datePicker);
                grid.addRow(3, new Label("Time"), timeBox);
                grid.addRow(4, new Label("Reason"), reasonField);

                dialog.getDialogPane().setContent(grid);
                dialog.getDialogPane().getButtonTypes()
                        .addAll(ButtonType.OK, ButtonType.CANCEL);

                if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
                    return;
                }

                if (patientBox.getValue() == null || doctorBox.getValue() == null
                        || datePicker.getValue() == null || timeBox.getValue() == null
                        || reasonField.getText().trim().isEmpty()) {
                    showAlert(Alert.AlertType.WARNING, "Please fill in every field.");
                    return;
                }

                int patientId = patientIds.get(patientBox.getValue());
                int doctorId = doctorIds.get(doctorBox.getValue());
                java.time.LocalDate date = datePicker.getValue();
                java.time.LocalTime time = parseTime(timeBox.getValue());
                String reason = reasonField.getText().trim();

                AsyncRunner.run(
                        () -> service.schedule(patientId, doctorId, date, time, reason),
                        problem -> {
                            if (problem != null) {
                                showAlert(Alert.AlertType.WARNING, problem);
                            } else {
                                showAlert(Alert.AlertType.INFORMATION, "Appointment scheduled successfully!");
                                reload.run();
                            }
                        },
                        error -> showAlert(Alert.AlertType.ERROR, "Database error: " + error.getMessage()));
    }

    // =========================
    // TIME HELPERS
    // =========================

    private static final java.time.format.DateTimeFormatter TIME_FORMAT =
            java.time.format.DateTimeFormatter.ofPattern("hh:mm a", java.util.Locale.ENGLISH);

    private static String formatTime(java.time.LocalTime t) {
        return t.format(TIME_FORMAT);
    }

    private static java.time.LocalTime parseTime(String text) {
        return java.time.LocalTime.parse(text, TIME_FORMAT);
    }

    /**
     * Fills the time box with the free slots of the doctor on the chosen date.
     * If {@code jumpToNextFreeDay} is true and that day has no free slot (for example it is
     * already evening, or the doctor does not work that weekday) the date picker is moved to the
     * next day that has one. The prompt text always says why the box is empty.
     */
    private static void refreshSlots(ComboBox<String> timeBox, Integer doctorId,
                                     DatePicker datePicker, boolean jumpToNextFreeDay) {

        timeBox.getItems().clear();
        timeBox.setValue(null);

        if (doctorId == null || datePicker.getValue() == null) {
            timeBox.setPromptText("Select a doctor and a date first");
            return;
        }

        int minutes = slotMinutes();
        java.time.LocalDate wanted = datePicker.getValue();

        AsyncRunner.run(() -> {
            java.util.List<java.time.LocalTime> slots = service().freeSlots(doctorId, wanted, minutes);
            java.time.LocalDate day = wanted;
            if (slots.isEmpty() && jumpToNextFreeDay) {
                for (int i = 1; i < 60 && slots.isEmpty(); i++) {
                    day = wanted.plusDays(i);
                    slots = service().freeSlots(doctorId, day, minutes);
                }
                if (slots.isEmpty()) {
                    day = wanted;
                }
            }
            return new Object[]{day, slots};
        }, result -> {
            @SuppressWarnings("unchecked")
            java.util.List<java.time.LocalTime> slots = (java.util.List<java.time.LocalTime>) result[1];
            java.time.LocalDate day = (java.time.LocalDate) result[0];
            if (!day.equals(datePicker.getValue())) {
                datePicker.setValue(day);          // fires no reload: the value change is ours
            }
            timeBox.getItems().clear();
            for (java.time.LocalTime t : slots) {
                timeBox.getItems().add(formatTime(t));
            }
            timeBox.setPromptText(slots.isEmpty()
                    ? "No free times on this day (doctor off or fully booked)"
                    : "Select a time");
        }, error -> timeBox.setPromptText("Could not load times: " + error.getMessage()));
    }

    private static AdminService service() {
        return new AdminService();
    }

    /** Past days cannot be chosen in a date picker. */
    private static void disablePastDates(DatePicker picker) {
        picker.setDayCellFactory(p -> new DateCell() {
            @Override
            public void updateItem(java.time.LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                if (!empty && item.isBefore(java.time.LocalDate.now())) {
                    setDisable(true);
                    setStyle("-fx-background-color: #eeeeee;");
                }
            }
        });
    }

    /** Slot length in minutes from the admin's System Settings (default 30). */
    private static int slotMinutes() {
        try {
            int m = Integer.parseInt(com.healthcare.service.SettingsService
                    .getSlotDuration().replaceAll("\\D", ""));
            return m > 0 ? m : 30;
        } catch (NumberFormatException e) {
            return 30;
        }
    }

    // =========================
    // TABLE COLUMN HELPER
    // =========================

    private TableColumn<AppointmentRow, String> column(
            String heading,
            double width,
            java.util.function.Function<AppointmentRow, String> getter
    ) {

        TableColumn<AppointmentRow, String> column =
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
    // ALERT METHOD
    // =========================

    private void showAlert(
            Alert.AlertType type,
            String message
    ) {

        Alert alert = new Alert(type);

        alert.setTitle("Appointment Management");
        alert.setHeaderText(null);
        alert.setContentText(message);

        alert.showAndWait();
    }
}
