package com.healthcare;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.Parent;
import javafx.stage.Stage;
public class DoctorPatientRecordsView extends BaseView {
    private final com.healthcare.service.RecordService records = new com.healthcare.service.RecordService();
    private java.util.List<com.healthcare.dao.MedicalRecordDAO.PatientSummary> loadedPatients = new java.util.ArrayList<>();

    @Override
    protected AsyncRunner.Job loader() {
        return () -> loadedPatients = records.patientsOf(com.healthcare.model.UserSession.getCurrentUser());
    }

    @Override
    protected String title() {
        return "Patient Records - Online Healthcare";
    }
    @Override
    protected Parent build(Stage stage) {
        // =========================
        // TITLE
        // =========================
        Label title = new Label("Patient Records");
        title.setFont(
                Font.font("Arial", FontWeight.BOLD, 26)
        );
        title.setTextFill(
                Color.web("#1E3A5F")
        );
        Label subtitle = new Label(
                "View patient information and medical records."
        );
        subtitle.setTextFill(
                Color.web("#607D8B")
        );
        // =========================
        // TABLE
        // =========================
        TableView<PatientRecord> table =
                new TableView<>();
        TableColumn<PatientRecord, String> nameColumn =
                new TableColumn<>("Patient Name");
        nameColumn.setCellValueFactory(
                data -> data.getValue().nameProperty()
        );
        TableColumn<PatientRecord, String> idColumn =
                new TableColumn<>("Patient ID");
        idColumn.setCellValueFactory(
                data -> data.getValue().idProperty()
        );
        TableColumn<PatientRecord, String> ageColumn =
                new TableColumn<>("Age");
        ageColumn.setCellValueFactory(
                data -> data.getValue().ageProperty()
        );
        TableColumn<PatientRecord, String> diagnosisColumn =
                new TableColumn<>("Diagnosis");
        diagnosisColumn.setCellValueFactory(
                data -> data.getValue().diagnosisProperty()
        );
        table.getColumns().addAll(
                nameColumn,
                idColumn,
                ageColumn,
                diagnosisColumn
        );
        // =========================
        // LOAD PATIENTS FROM DATABASE
        // =========================
        for (com.healthcare.dao.MedicalRecordDAO.PatientSummary p : loadedPatients) {
            table.getItems().add(
                    new PatientRecord(p.name, String.format("P%04d", p.patientId), p.age, p.lastDiagnosis));
        }
        table.setPrefHeight(350);
        // =========================
        // RECORD DETAILS
        // =========================
        Label detailsLabel =
                new Label("Patient Details");
        detailsLabel.setFont(
                Font.font("Arial", FontWeight.BOLD, 16)
        );
        TextArea detailsArea =
                new TextArea();
        detailsArea.setPromptText(
                "Select a patient to view medical details..."
        );
        detailsArea.setPrefRowCount(5);
        detailsArea.setWrapText(true);
        // =========================
        // VIEW BUTTON
        // =========================
        Button viewButton =
                new Button("View Patient Details");
        viewButton.setPrefHeight(40);
        viewButton.setStyle(
                "-fx-background-color: #1976D2;" +
                        "-fx-text-fill: white;" +
                        "-fx-font-weight: bold;" +
                        "-fx-cursor: hand;"
        );
        viewButton.setOnAction(event -> {
            PatientRecord selected =
                    table.getSelectionModel()
                            .getSelectedItem();
            if (selected == null) {
                detailsArea.setText(
                        "Please select a patient first."
                );
            } else {
                loadDetails(selected, detailsArea, viewButton);
            }
        });
        // =========================
        // ADD / UPDATE RECORD
        // =========================
        Button editButton =
                new Button("Add / Update Record");
        editButton.setPrefHeight(40);
        editButton.setOnAction(event -> {
            PatientRecord selected =
                    table.getSelectionModel().getSelectedItem();
            if (selected == null) {
                detailsArea.setText("Please select a patient first.");
                return;
            }
            editRecordDialog(selected, () -> loadDetails(selected, detailsArea, editButton), editButton);
        });
        // =========================
        // EDIT HEALTH PROFILE (conditions, allergies ... - only doctors may change these)
        // =========================
        Button healthButton =
                new Button("Edit Health Profile");
        healthButton.setPrefHeight(40);
        healthButton.setOnAction(event -> {
            PatientRecord selected =
                    table.getSelectionModel().getSelectedItem();
            if (selected == null) {
                detailsArea.setText("Please select a patient first.");
                return;
            }
            editHealthProfileDialog(selected, () -> loadDetails(selected, detailsArea, healthButton), healthButton);
        });
        // =========================
        // BACK BUTTON
        // =========================
        Button backButton =
                new Button("← Back to Dashboard");
        backButton.setOnAction(event -> {
            DoctorDashboard dashboard =
                    new DoctorDashboard();
            dashboard.show(stage);
        });
        // =========================
        // BUTTON AREA
        // =========================
        HBox buttons =
                new HBox(15);
        buttons.setAlignment(
                Pos.CENTER_LEFT
        );
        buttons.getChildren().addAll(
                viewButton,
                editButton,
                healthButton,
                backButton
        );
        // =========================
        // CARD
        // =========================
        VBox card =
                new VBox(20);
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
                detailsLabel,
                detailsArea,
                buttons
        );
        // =========================
        // ROOT
        // =========================
        StackPane root =
                new StackPane();
        root.setPadding(
                new Insets(30)
        );
        root.setStyle(
                "-fx-background-color: #F7FAFC;"
        );
        root.getChildren().add(card);
        // =========================
        // SCENE
        // =========================
        return root;
    }
    /**
     * Dialog where the doctor writes a new record or updates one of his own.
     *
     * @return true if something was saved
     */
    private void editRecordDialog(PatientRecord patient, Runnable onSaved, Button trigger) {
        com.healthcare.model.User doctor = com.healthcare.model.UserSession.getCurrentUser();
        int patientId = Integer.parseInt(patient.getId().substring(1));

        AsyncRunner.run(
                () -> records.editable(doctor, patientId),
                existing -> showRecordDialog(patient, patientId, doctor, existing, onSaved, trigger),
                error -> new Alert(Alert.AlertType.ERROR, "Could not load records: " + error.getMessage()).show(),
                trigger);
    }

    private void showRecordDialog(PatientRecord patient, int patientId, com.healthcare.model.User doctor,
                                  java.util.List<com.healthcare.dao.MedicalRecordDAO.EditableRecord> existing,
                                  Runnable onSaved, Button trigger) {
        final String NEW_RECORD = "+ New record";
        ComboBox<Object> recordBox = new ComboBox<>();
        recordBox.getItems().add(NEW_RECORD);
        recordBox.getItems().addAll(existing);
        recordBox.setValue(NEW_RECORD);
        TextField diagnosisField = new TextField();
        diagnosisField.setPromptText("Diagnosis (required)");
        TextArea prescriptionArea = new TextArea();
        prescriptionArea.setPromptText("Prescription");
        prescriptionArea.setPrefRowCount(3);
        TextArea notesArea = new TextArea();
        notesArea.setPromptText("Notes / medical advice");
        notesArea.setPrefRowCount(3);
        recordBox.setOnAction(e -> {
            Object v = recordBox.getValue();
            if (v instanceof com.healthcare.dao.MedicalRecordDAO.EditableRecord r) {
                diagnosisField.setText(r.diagnosis);
                prescriptionArea.setText(r.prescription);
                notesArea.setText(r.notes);
            } else {
                diagnosisField.clear();
                prescriptionArea.clear();
                notesArea.clear();
            }
        });
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(15));
        grid.addRow(0, new Label("Record"), recordBox);
        grid.addRow(1, new Label("Diagnosis"), diagnosisField);
        grid.addRow(2, new Label("Prescription"), prescriptionArea);
        grid.addRow(3, new Label("Notes"), notesArea);
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Patient Record");
        dialog.setHeaderText(patient.getName() + " (" + patient.getId() + ")");
        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        String diagnosis = diagnosisField.getText().trim();
        if (diagnosis.isEmpty()) {
            new Alert(Alert.AlertType.WARNING, "Diagnosis is required.").show();
            return;
        }
        String prescription = prescriptionArea.getText().trim();
        String notes = notesArea.getText().trim();
        Object chosen = recordBox.getValue();

        AsyncRunner.runJob(() -> {
            if (chosen instanceof com.healthcare.dao.MedicalRecordDAO.EditableRecord r) {
                records.updateRecord(doctor, r.recordId, diagnosis, prescription, notes);
            } else {
                records.addRecord(doctor, patientId, diagnosis, prescription, notes);
            }
        }, () -> {
            new Alert(Alert.AlertType.INFORMATION, "Medical record saved successfully!").show();
            onSaved.run();
        }, error -> new Alert(Alert.AlertType.ERROR, "Could not save: " + error.getMessage()).show(), trigger);
    }

    /** Dialog where the doctor edits the patient's health profile (conditions, allergies,
     * medicines ...). Patients see these values but cannot change them. @return true if something was saved
     */
    private void editHealthProfileDialog(PatientRecord patient, Runnable onSaved, Button trigger) {
        com.healthcare.model.User doctor = com.healthcare.model.UserSession.getCurrentUser();
        int patientId = Integer.parseInt(patient.getId().substring(1));

        AsyncRunner.run(
                () -> records.healthNotes(doctor, patientId),
                saved -> showHealthDialog(patient, patientId, doctor, saved, onSaved, trigger),
                error -> new Alert(Alert.AlertType.ERROR,
                        "Could not load the health profile: " + error.getMessage()).show(),
                trigger);
    }

    private void showHealthDialog(PatientRecord patient, int patientId, com.healthcare.model.User doctor,
                                  java.util.Map<String, String> saved, Runnable onSaved, Button trigger) {
        String[] conditionNames = {"Diabetes", "High Blood Pressure", "Heart Disease",
                "Thyroid", "Asthma", "Other"};
        CheckBox[] conditionBoxes = new CheckBox[conditionNames.length];
        FlowPane conditionPane = new FlowPane(15, 8);
        String savedConditions = saved.getOrDefault(
                com.healthcare.dao.PatientHealthDAO.CONDITIONS, "");
        for (int i = 0; i < conditionNames.length; i++) {
            conditionBoxes[i] = new CheckBox(conditionNames[i]);
            conditionBoxes[i].setSelected(savedConditions.contains(conditionNames[i]));
            conditionPane.getChildren().add(conditionBoxes[i]);
        }
        String[][] fields = {
                {com.healthcare.dao.PatientHealthDAO.PREVIOUS_DISEASES, "Previous diseases"},
                {com.healthcare.dao.PatientHealthDAO.SURGERIES, "Surgeries"},
                {com.healthcare.dao.PatientHealthDAO.FAMILY_HISTORY, "Family history"},
                {com.healthcare.dao.PatientHealthDAO.MEDICINE_ALLERGIES, "Medicine allergies"},
                {com.healthcare.dao.PatientHealthDAO.FOOD_ALLERGIES, "Food allergies"},
                {com.healthcare.dao.PatientHealthDAO.OTHER_ALLERGIES, "Other allergies"},
                {com.healthcare.dao.PatientHealthDAO.MEDICATIONS, "Current medications"},
                {com.healthcare.dao.PatientHealthDAO.VACCINATIONS, "Vaccinations"},
                {com.healthcare.dao.PatientHealthDAO.TEST_RESULTS, "Test results"},
                {com.healthcare.dao.PatientHealthDAO.MEDICAL_NOTES, "Diagnosis / medical notes"}
        };
        TextArea[] areas = new TextArea[fields.length];
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(15));
        grid.addRow(0, new Label("Conditions"), conditionPane);
        for (int i = 0; i < fields.length; i++) {
            areas[i] = new TextArea(saved.getOrDefault(fields[i][0], ""));
            areas[i].setPrefRowCount(2);
            areas[i].setWrapText(true);
            areas[i].setPrefWidth(420);
            grid.addRow(i + 1, new Label(fields[i][1]), areas[i]);
        }
        ScrollPane scroll = new ScrollPane(grid);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(430);
        scroll.setPrefViewportWidth(640);
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Health Profile");
        dialog.setHeaderText(patient.getName() + " (" + patient.getId() + ")");
        dialog.getDialogPane().setContent(scroll);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        java.util.List<String> picked = new java.util.ArrayList<>();
        for (CheckBox box : conditionBoxes) {
            if (box.isSelected()) {
                picked.add(box.getText());
            }
        }
        java.util.Map<String, String> values = new java.util.LinkedHashMap<>();
        values.put(com.healthcare.dao.PatientHealthDAO.CONDITIONS, String.join(", ", picked));
        for (int i = 0; i < fields.length; i++) {
            values.put(fields[i][0], areas[i].getText().trim());
        }

        AsyncRunner.runJob(
                () -> records.saveHealthNotes(doctor, patientId, values),
                () -> {
                    new Alert(Alert.AlertType.INFORMATION, "Health profile saved successfully!").show();
                    onSaved.run();
                },
                error -> new Alert(Alert.AlertType.ERROR, "Could not save: " + error.getMessage()).show(),
                trigger);
    }

    /** Loads the doctor's own records of the patient in the background and shows them. */
    private void loadDetails(PatientRecord selected, TextArea target, Button trigger) {
        com.healthcare.model.User doctor = com.healthcare.model.UserSession.getCurrentUser();

        StringBuilder text = new StringBuilder();
        text.append("Patient Name: ").append(selected.getName())
                .append("\nPatient ID: ").append(selected.getId())
                .append("\nAge: ").append(selected.getAge())
                .append("\n\nMedical Records:");

        AsyncRunner.run(
                () -> records.myRecordsAbout(doctor, Integer.parseInt(selected.getId().substring(1))),
                list -> {
                    if (list.isEmpty()) {
                        text.append("\nNo medical record written yet.");
                    }
                    for (com.healthcare.dao.MedicalRecordDAO.RecordItem r : list) {
                        text.append("\n\n").append(r.date).append(" - ").append(r.diagnosis);
                        if (!r.prescription.isEmpty()) {
                            text.append("\nPrescription: ").append(r.prescription);
                        }
                        if (!r.notes.isEmpty()) {
                            text.append("\nNotes: ").append(r.notes);
                        }
                    }
                    target.setText(text.toString());
                },
                error -> {
                    text.append("\nCould not load records: ").append(error.getMessage());
                    target.setText(text.toString());
                },
                trigger);
    }

    // =====================================================
    public static class PatientRecord {
        private final StringProperty name;
        private final StringProperty id;
        private final StringProperty age;
        private final StringProperty diagnosis;
        public PatientRecord(String name, String id, String age, String diagnosis) {
            this.name = new SimpleStringProperty(name);
            this.id = new SimpleStringProperty(id);
            this.age = new SimpleStringProperty(age);
            this.diagnosis = new SimpleStringProperty(diagnosis);
        }
        public StringProperty nameProperty() {
            return name;
        }
        public StringProperty idProperty() {
            return id;
        }
        public StringProperty ageProperty() {
            return age;
        }
        public StringProperty diagnosisProperty() {
            return diagnosis;
        }
        public String getName() {
            return name.get();
        }
        public String getId() {
            return id.get();
        }
        public String getAge() {
            return age.get();
        }
        public String getDiagnosis() {
            return diagnosis.get();
        }
    }
}