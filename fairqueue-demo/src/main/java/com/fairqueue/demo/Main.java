package com.fairqueue.demo;

import com.fairqueue.demo.controller.MainShellController;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.Objects;

/**
 * JavaFX desktop application entry point for FairQueue.
 */
public final class Main extends Application {

    @Override
    public void start(Stage primaryStage) throws IOException {
        FXMLLoader loader = new FXMLLoader(
                Objects.requireNonNull(
                        Main.class.getResource("/com/fairqueue/demo/fxml/main-shell.fxml"),
                        "main-shell.fxml not found"));
        Parent root = loader.load();
        MainShellController controller = loader.getController();

        Scene scene = new Scene(root, 1340, 840);
        scene.getStylesheets().add(
                Objects.requireNonNull(
                        Main.class.getResource("/com/fairqueue/demo/css/fairqueue-light.css"),
                        "fairqueue-light.css not found")
                        .toExternalForm());

        primaryStage.setTitle("FairQueue — Intelligent Fairness-Aware Queue Operations");
        primaryStage.setMinWidth(1080);
        primaryStage.setMinHeight(700);
        primaryStage.setScene(scene);
        primaryStage.setOnCloseRequest(event -> controller.shutdown());
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
