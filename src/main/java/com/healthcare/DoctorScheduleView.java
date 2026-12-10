package com.healthcare;

import javafx.geometry.Insets;
import javafx.scene.control.*;
        import javafx.scene.layout.*;
        import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.Parent;
import javafx.stage.Stage;

public class DoctorScheduleView extends BaseView {
    private java.util.List<com.healthcare.dao.ScheduleDAO.Slot> weekly = new java.util.ArrayList<>();
    private java.util.List<com.healthcare.model.PatientAppointment> myAppointments = new java.util.ArrayList<>();

    //loads the weekly schedule before the screen is built
    @Override
    protected AsyncRunner.Job loader() {
        return () -> {
            int id = com.healthcare.model.UserSession.getUserId();
            weekly = scheduleService.weeklySchedule(id);
            myAppointments = new com.healthcare.service.DoctorService().appointmentsOf(id);
        };
    }

    private final com.healthcare.service.ScheduleService scheduleService =
            new com.healthcare.service.ScheduleService();

    @Override
    protected String title() {
        return "MediCare - Doctor Schedule";
    }

    //builds the schedule screen
    @Override
    protected Parent build(Stage stage) {
        Label title = new Label("Doctor Schedule");
        title.setFont(Font.font("Arial", FontWeight.BOLD, 26));
        title.setTextFill(Color.web("#1E3A5F"));

        Label subtitle = new Label(
                "Manage your available days and consultation timings."
        );
        subtitle.setTextFill(Color.web("#607D8B"));

        Label dayLabel = new Label("Select Day");
        dayLabel.setFont(
                Font.font("Arial", FontWeight.BOLD, 13)
        );

        ComboBox<String> dayBox = new ComboBox<>();

        dayBox.getItems().addAll(
                "Monday",
                "Tuesday",
                "Wednesday",
                "Thursday",
                "Friday",
                "Saturday"
        );

        dayBox.setPromptText("Choose a day");
        dayBox.setMaxWidth(Double.MAX_VALUE);
        dayBox.setPrefHeight(40);

        Label startLabel = new Label("Start Time");
        startLabel.setFont(
                Font.font("Arial", FontWeight.BOLD, 13)
        );

        ComboBox<String> startTimeBox = new ComboBox<>();

        startTimeBox.getItems().addAll(
                "09:00 AM",
                "10:00 AM",
                "11:00 AM",
                "12:00 PM",
                "02:00 PM",
                "03:00 PM",
                "04:00 PM"
        );

        startTimeBox.setPromptText("Select start time");
        startTimeBox.setMaxWidth(Double.MAX_VALUE);
        startTimeBox.setPrefHeight(40);

        Label endLabel = new Label("End Time");
        endLabel.setFont(
                Font.font("Arial", FontWeight.BOLD, 13)
        );

        ComboBox<String> endTimeBox = new ComboBox<>();

        endTimeBox.getItems().addAll(
                "10:00 AM",
                "11:00 AM",
                "12:00 PM",
                "01:00 PM",
                "03:00 PM",
                "04:00 PM",
                "05:00 PM"
        );

        endTimeBox.setPromptText("Select end time");
        endTimeBox.setMaxWidth(Double.MAX_VALUE);
        endTimeBox.setPrefHeight(40);

        Label statusLabel = new Label("Schedule Status");
        statusLabel.setFont(
                Font.font("Arial", FontWeight.BOLD, 13)
        );

        CheckBox availableBox = new CheckBox(
                "Available for appointments"
        );

        availableBox.setSelected(true);

        Button saveButton = new Button("SAVE SCHEDULE");

        saveButton.setMaxWidth(Double.MAX_VALUE);
        saveButton.setPrefHeight(45);

        saveButton.setStyle(
                "-fx-background-color: #1976D2;" +
                        "-fx-text-fill: white;" +
                        "-fx-font-size: 14px;" +
                        "-fx-font-weight: bold;" +
                        "-fx-background-radius: 6px;" +
                        "-fx-cursor: hand;"
        );

        Label message = new Label();

        message.setFont(
                Font.font("Arial", FontWeight.BOLD, 13)
        );

        Label weekTitle = new Label("Your current weekly schedule");
        weekTitle.setFont(Font.font("Arial", FontWeight.BOLD, 13));

        Label weekText = new Label(weeklyText());
        weekText.setTextFill(Color.web("#607D8B"));
        weekText.setWrapText(true);

        dayBox.valueProperty().addListener((obs, oldDay, newDay) -> {
            availableBox.setSelected(false);
            startTimeBox.setValue(null);
            endTimeBox.setValue(null);

            if (newDay == null) {
                return;
            }

            for (com.healthcare.dao.ScheduleDAO.Slot slot : weekly) {
                if (slot.day.equals(newDay)) {
                    String from = com.healthcare.service.ScheduleService.format(slot.start);
                    String to = com.healthcare.service.ScheduleService.format(slot.end);

                    availableBox.setSelected(true);
                    startTimeBox.setValue(startTimeBox.getItems().contains(from) ? from : null);
                    endTimeBox.setValue(endTimeBox.getItems().contains(to) ? to : null);
                    break;
                }
            }
        });

        saveButton.setOnAction(event -> {
            String day = dayBox.getValue();
            String startTime = startTimeBox.getValue();
            String endTime = endTimeBox.getValue();
            boolean available = availableBox.isSelected();

            if (day == null
                    || (available && (startTime == null || endTime == null))) {
                message.setText(
                        "Please complete all schedule details."
                );

                message.setTextFill(Color.RED);
                return;
            }

            int doctorId = com.healthcare.model.UserSession.getUserId();

            AsyncRunner.run(() -> {
                String problem = scheduleService.save(doctorId, day, startTime, endTime, available);
                if (problem == null) {
                    weekly = scheduleService.weeklySchedule(doctorId);
                }
                return problem;
            }, problem -> {
                if (problem != null) {
                    message.setText(problem);
                    message.setTextFill(Color.RED);
                    return;
                }
                message.setText(available
                        ? "Schedule saved successfully!"
                        : day + " is now marked as not available.");
                message.setTextFill(Color.GREEN);
                weekText.setText(weeklyText());
            }, error -> {
                message.setText("Database error: " + error.getMessage());
                message.setTextFill(Color.RED);
            }, saveButton);
        });

        Label calendarTitle = new Label("Appointment calendar");
        calendarTitle.setFont(Font.font("Arial", FontWeight.BOLD, 13));

        java.util.Map<java.time.LocalDate, java.util.List<
                com.healthcare.model.PatientAppointment>> byDay = new java.util.HashMap<>();
        for (com.healthcare.model.PatientAppointment a : myAppointments) {
            if (!"Cancelled".equals(a.getStatus())) {
                byDay.computeIfAbsent(a.getDate(), d -> new java.util.ArrayList<>()).add(a);
            }
        }

        Label dayAppointments = new Label("Pick a date to see its appointments.");
        dayAppointments.setWrapText(true);
        dayAppointments.setTextFill(Color.web("#607D8B"));

        DatePicker calendar = new DatePicker();
        calendar.setPromptText("Choose a date");
        calendar.setMaxWidth(Double.MAX_VALUE);

        calendar.setDayCellFactory(picker -> new DateCell() {
            //greys out past dates in the date picker
            @Override
            public void updateItem(java.time.LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                if (!empty && byDay.containsKey(item)) {
                    setStyle("-fx-background-color: #BBDEFB; -fx-font-weight: bold;");
                }
            }
        });

        calendar.setOnAction(event -> {
            java.time.LocalDate day = calendar.getValue();
            java.util.List<com.healthcare.model.PatientAppointment> list =
                    day == null ? null : byDay.get(day);

            if (list == null || list.isEmpty()) {
                dayAppointments.setText("No appointments on this day.");
                return;
            }

            list.sort(java.util.Comparator.comparing(
                    com.healthcare.model.PatientAppointment::getTime));

            StringBuilder sb = new StringBuilder();
            for (com.healthcare.model.PatientAppointment a : list) {
                sb.append(a.getTimeDisplay()).append("  -  ")
                        .append(a.getPatientName()).append("  (")
                        .append(a.getStatus()).append(")");
                if (!a.getReason().isEmpty()) {
                    sb.append("\n      ").append(a.getReason());
                }
                sb.append("\n");
            }
            dayAppointments.setText(sb.toString().trim());
        });

        Button backButton =
                new Button("← Back to Dashboard");

        backButton.setOnAction(event -> {
            DoctorDashboard dashboard =
                    new DoctorDashboard();

            dashboard.show(stage);
        });

        VBox form = new VBox(10);

        form.getChildren().addAll(
                dayLabel,
                dayBox,

                startLabel,
                startTimeBox,

                endLabel,
                endTimeBox,

                statusLabel,
                availableBox,

                saveButton,
                message,
                weekTitle,
                weekText,
                calendarTitle,
                calendar,
                dayAppointments,
                backButton
        );

        VBox card = new VBox(20);

        card.setPadding(new Insets(30));

        card.setMaxWidth(500);

        card.setStyle(
                "-fx-background-color: white;" +
                        "-fx-background-radius: 12px;" +
                        "-fx-border-color: #E0E0E0;" +
                        "-fx-border-radius: 12px;"
        );

        card.getChildren().addAll(
                title,
                subtitle,
                form
        );

        StackPane root = new StackPane();

        root.setPadding(new Insets(30));

        root.setStyle(
                "-fx-background-color: #F7FAFC;"
        );

        ScrollPane scroll = new ScrollPane(card);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent;");
        root.getChildren().add(scroll);

        return root;
    }

    //returns the weekly schedule as plain text
    private String weeklyText() {
        StringBuilder sb = new StringBuilder();

        for (com.healthcare.dao.ScheduleDAO.Slot slot : weekly) {
            sb.append(slot.day).append(":  ")
                    .append(com.healthcare.service.ScheduleService.format(slot.start))
                    .append(" - ")
                    .append(com.healthcare.service.ScheduleService.format(slot.end))
                    .append("\n");
        }

        return sb.length() == 0
                ? "No working hours saved yet. Patients cannot book you until you add some."
                : sb.toString().trim();
    }
}
