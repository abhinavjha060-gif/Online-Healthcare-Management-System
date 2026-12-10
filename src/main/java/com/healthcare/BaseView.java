package com.healthcare;

import com.healthcare.model.UserSession;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public abstract class BaseView {
    //builds the content of the screen
    protected abstract Parent build(Stage stage);

    //returns the window title of the screen
    protected abstract String title();

    //hook that runs after the screen is shown
    protected void onShown() { }

    //returns the stylesheets used by the screen
    protected String[] stylesheets() {
        return new String[0];
    }

    //returns the data loading job that runs before the screen is built
    protected AsyncRunner.Job loader() {
        return null;
    }

    //loads the data in the background and then shows the screen
    public final void show(Stage stage) {
        updateSessionTimer(stage);

        AsyncRunner.Job job = loader();
        if (job == null) {
            display(stage, build(stage));
            return;
        }

        ProgressIndicator big = new ProgressIndicator();
        big.setMaxSize(60, 60);
        Label text = new Label("Loading...");
        text.setStyle("-fx-text-fill: #64748B; -fx-font-size: 14px;");
        VBox shell = new VBox(14, big, text);
        shell.setAlignment(Pos.CENTER);
        shell.setStyle("-fx-background-color: #F4F8FC;");
        Navigator.show(stage, shell, title(), stylesheets());

        AsyncRunner.runJob(job, () -> {
            if (stage.getScene() == null || stage.getScene().getRoot() != shell) {
                return;
            }
            display(stage, build(stage));
        }, error -> {
            if (stage.getScene() == null || stage.getScene().getRoot() != shell) {
                return;
            }
            showLoadError(stage, shell, error);
        });
    }

    //puts the built content into the window
    private void display(Stage stage, Parent content) {
        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setMaxSize(34, 34);
        spinner.setMouseTransparent(true);
        spinner.visibleProperty().bind(AsyncRunner.busyProperty());
        StackPane.setAlignment(spinner, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(spinner, new Insets(0, 18, 18, 0));

        Navigator.show(stage, new StackPane(content, spinner), title(), stylesheets());
        onShown();
    }

    //shows an error page when loading fails
    private void showLoadError(Stage stage, VBox shell, Throwable error) {
        error.printStackTrace();
        Label message = new Label("This screen could not be loaded.\n" + error.getMessage());
        message.setWrapText(true);
        message.setMaxWidth(520);
        message.setStyle("-fx-text-fill: #B91C1C; -fx-font-size: 14px;");

        Button retry = new Button("Retry");
        retry.setOnAction(e -> show(stage));

        Button login = new Button("Back to login");
        login.setOnAction(e -> {
            UserSession.clear();
            new LoginView().show(stage);
        });
        shell.getChildren().setAll(message, retry, login);
    }

    //starts or stops the idle timer depending on who is logged in
    private static void updateSessionTimer(Stage stage) {
        if (UserSession.isLoggedIn()) {
            Platform.runLater(() -> IdleLogout.arm(stage));
        } else {
            IdleLogout.disarm();
        }
    }
}
