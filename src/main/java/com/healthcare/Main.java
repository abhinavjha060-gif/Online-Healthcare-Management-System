package com.healthcare;

import com.healthcare.database.DatabaseInitializer;
import com.healthcare.database.DatabaseConnection;
import com.healthcare.service.SettingsService;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.sql.SQLException;
import java.util.Optional;

/**
 * Entry point. Start-up never needs a manual SQL step:
 * <ol>
 *   <li>a splash screen appears at once</li>
 *   <li>in the background: connect to the MySQL server, create database + tables, seed demo data
 *       on the very first run</li>
 *   <li>wrong login / missing rights -> the credentials dialog opens and start-up is retried;
 *       any other problem -> Retry or Quit</li>
 *   <li>then the login screen opens</li>
 * </ol>
 */
public class Main extends Application {

    private Stage splash;

    @Override
    public void start(Stage stage) {

        Label title = new Label("MediCare");
        title.setStyle("-fx-font-size: 30px; -fx-font-weight: bold; -fx-text-fill: #0F2A47;");
        Label text = new Label("Preparing the database...");
        text.setStyle("-fx-text-fill: #64748B; -fx-font-size: 13px;");
        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setMaxSize(40, 40);

        VBox box = new VBox(14, title, spinner, text);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(30));
        box.setStyle("-fx-background-color: white; -fx-border-color: #BFD3E6; -fx-border-width: 1;");

        splash = new Stage(StageStyle.UNDECORATED);
        splash.setScene(new Scene(box, 360, 220));
        splash.show();

        startUp(stage);
    }

    /** Runs the set-up in the background; repeats after the credentials dialog or "Retry". */
    private void startUp(Stage stage) {

        Task<Void> setup = new Task<>() {
            @Override
            protected Void call() throws Exception {
                DatabaseConnection.reload();
                DatabaseConnection.testServer();            // the server answers and accepts the login
                DatabaseInitializer.initialize();           // database, tables, demo data (first run only)
                DatabaseInitializer.restrictAccount();      // afterwards: limited MySQL account
                SettingsService.preload();
                return null;
            }
        };

        setup.setOnSucceeded(e -> {
            splash.close();
            new LoginView().show(stage);
        });

        setup.setOnFailed(e -> {
            Throwable error = setup.getException();
            error.printStackTrace();

            int code = sqlCodeOf(error);
            boolean credentialsProblem = code == 1045 || code == 1044 || code == 1142 || code == 1227;

            if (credentialsProblem) {
                // wrong user / password / not enough rights: ask for an account and try again
                boolean saved = DbCredentialsDialog.ask(splash, "MySQL said: " + rootMessage(error));
                if (saved) {
                    startUp(stage);
                } else {
                    Platform.exit();
                }
                return;
            }

            Alert alert = new Alert(Alert.AlertType.ERROR, "", ButtonType.OK, ButtonType.CANCEL);
            ((javafx.scene.control.Button) alert.getDialogPane().lookupButton(ButtonType.OK)).setText("Retry");
            ((javafx.scene.control.Button) alert.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Quit");
            alert.setTitle("Database not reachable");
            alert.setHeaderText("MediCare could not set up its database");
            alert.setContentText("Server: " + DatabaseConnection.serverUrl() + "\n"
                    + "Reason: " + rootMessage(error) + "\n\n"
                    + "Make sure the MySQL service is running, then choose Retry.");
            alert.initOwner(splash);

            Optional<ButtonType> choice = alert.showAndWait();
            if (choice.isPresent() && choice.get() == ButtonType.OK) {
                startUp(stage);
            } else {
                Platform.exit();
            }
        });

        Thread thread = new Thread(setup, "healthcare-startup");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    public void stop() {
        AsyncRunner.shutdown();
    }

    private static int sqlCodeOf(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getErrorCode() != 0) {
                return sql.getErrorCode();
            }
            if (t instanceof com.healthcare.exception.DataAccessException dae && dae.getSqlErrorCode() != 0) {
                return dae.getSqlErrorCode();
            }
        }
        return 0;
    }

    private static String rootMessage(Throwable error) {
        Throwable t = error;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        return t.getMessage() == null ? t.toString() : t.getMessage();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
