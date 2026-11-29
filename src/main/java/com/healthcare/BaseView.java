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

/**
 * Parent of every screen (template method pattern).
 * <p>{@link #show(Stage)} is final and always runs the same steps:
 * <ol>
 *   <li>{@link #loader()} - optional database work, run on a background thread while a spinner is shown</li>
 *   <li>{@link #build(Stage)} - builds the controls on the FX thread from the loaded data (no database access here)</li>
 *   <li>{@link #title()} - window title</li>
 *   <li>{@link #onShown()} - hook for things that start once the screen is visible</li>
 * </ol>
 * Subclasses only fill in the steps; they cannot change the order. A small spinner in the corner
 * shows whenever an {@link AsyncRunner} job is running.
 */
public abstract class BaseView {

    /** Builds the screen. Runs on the FX thread; must not touch the database. */
    protected abstract Parent build(Stage stage);

    /** Window title. */
    protected abstract String title();

    /** Called after the screen is on the stage. */
    protected void onShown() { }

    /** Optional stylesheets for this screen (none by default). */
    protected String[] stylesheets() {
        return new String[0];
    }

    /** Database work needed before build(); null = nothing to load. Runs on a pool thread. */
    protected AsyncRunner.Job loader() {
        return null;
    }

    public final void show(Stage stage) {

        updateSessionTimer(stage);

        AsyncRunner.Job job = loader();
        if (job == null) {
            display(stage, build(stage));
            return;
        }

        // loading shell: the window stays responsive while the data comes in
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
                return;                      // the user already went somewhere else
            }
            display(stage, build(stage));
        }, error -> {
            if (stage.getScene() == null || stage.getScene().getRoot() != shell) {
                return;
            }
            showLoadError(stage, shell, error);
        });
    }

    private void display(Stage stage, Parent content) {
        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setMaxSize(34, 34);
        spinner.setMouseTransparent(true);
        spinner.visibleProperty().bind(AsyncRunner.busyProperty());   // weak binding, no leak
        StackPane.setAlignment(spinner, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(spinner, new Insets(0, 18, 18, 0));

        Navigator.show(stage, new StackPane(content, spinner), title(), stylesheets());
        onShown();
    }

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

    /** Idle auto-logout runs only while somebody is logged in. */
    private static void updateSessionTimer(Stage stage) {
        if (UserSession.isLoggedIn()) {
            Platform.runLater(() -> IdleLogout.arm(stage));
        } else {
            IdleLogout.disarm();
        }
    }
}
