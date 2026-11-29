package com.healthcare;

import com.healthcare.database.DatabaseConnection;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.IOException;

/**
 * First-run dialog: asks for the MySQL host, port, user and password.
 * The login is tested on a background task and the dialog STAYS OPEN until the test works (or the
 * user cancels). Working values are saved to ~/.medicare/db.properties, so nothing has to be
 * edited inside the program folder.
 */
public final class DbCredentialsDialog {

    private DbCredentialsDialog() { }

    /** @return true when working credentials were saved, false when the user cancelled */
    public static boolean ask(Stage owner, String reason) {

        Dialog<Boolean> dialog = new Dialog<>();
        dialog.setTitle("MediCare - Database login");
        dialog.setHeaderText("MediCare needs a MySQL account");
        if (owner != null && owner.isShowing()) {
            dialog.initOwner(owner);
        }

        Label why = new Label(reason == null ? "" : reason);
        why.setWrapText(true);
        why.setMaxWidth(420);
        why.setStyle("-fx-text-fill: #B91C1C;");

        TextField host = new TextField(hostFromUrl());
        TextField port = new TextField(portFromUrl());
        TextField user = new TextField("root");
        PasswordField password = new PasswordField();
        password.setPromptText("MySQL password");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(10, 0, 0, 0));
        grid.add(new Label("Host"), 0, 0);
        grid.add(host, 1, 0);
        grid.add(new Label("Port"), 0, 1);
        grid.add(port, 1, 1);
        grid.add(new Label("User"), 0, 2);
        grid.add(user, 1, 2);
        grid.add(new Label("Password"), 0, 3);
        grid.add(password, 1, 3);

        Label status = new Label("Use an account that may create databases (for example root). "
                + "The first start creates the database for you.");
        status.setWrapText(true);
        status.setMaxWidth(420);
        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(22, 22);
        spinner.setVisible(false);

        dialog.getDialogPane().setContent(new VBox(10, why, grid, new HBox(8, spinner, status)));

        ButtonType connectType = new ButtonType("Connect", ButtonType.OK.getButtonData());
        dialog.getDialogPane().getButtonTypes().addAll(connectType, ButtonType.CANCEL);
        Button connect = (Button) dialog.getDialogPane().lookupButton(connectType);

        // keep the dialog open: test first, close only when the login works
        connect.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();

            String h = host.getText().trim();
            String u = user.getText().trim();
            String p = password.getText();
            int portNumber;
            try {
                portNumber = Integer.parseInt(port.getText().trim());
            } catch (NumberFormatException e) {
                status.setText("The port must be a number (MySQL usually uses 3306).");
                return;
            }
            if (h.isEmpty() || u.isEmpty()) {
                status.setText("Please enter the host and the user.");
                return;
            }

            spinner.setVisible(true);
            status.setText("Testing the login...");

            AsyncRunner.runJob(() -> {
                DatabaseConnection.testServer(h, portNumber, u, p);              // throws when it fails
                try {
                    DatabaseConnection.saveUserConfig(h, portNumber, u, p);
                } catch (IOException e) {
                    throw new IllegalStateException("Login works but could not be saved: " + e.getMessage(), e);
                }
            }, () -> {
                dialog.setResult(true);
                dialog.close();
            }, error -> {
                spinner.setVisible(false);
                status.setText("That did not work: " + error.getMessage());
            }, connect, host, port, user, password);
        });

        dialog.setResultConverter(button -> button == connectType ? Boolean.TRUE : Boolean.FALSE);
        return dialog.showAndWait().orElse(false);
    }

    private static String hostFromUrl() {
        String url = DatabaseConnection.getUrl();
        int start = url.indexOf("//");
        if (start < 0) {
            return "localhost";
        }
        String rest = url.substring(start + 2);
        String hostPort = rest.contains("/") ? rest.substring(0, rest.indexOf('/')) : rest;
        return hostPort.contains(":") ? hostPort.substring(0, hostPort.indexOf(':')) : hostPort;
    }

    private static String portFromUrl() {
        String url = DatabaseConnection.getUrl();
        int start = url.indexOf("//");
        if (start < 0) {
            return "3306";
        }
        String rest = url.substring(start + 2);
        String hostPort = rest.contains("/") ? rest.substring(0, rest.indexOf('/')) : rest;
        return hostPort.contains(":") ? hostPort.substring(hostPort.indexOf(':') + 1) : "3306";
    }

}
