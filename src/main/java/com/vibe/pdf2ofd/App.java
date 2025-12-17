package com.vibe.pdf2ofd;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class App extends Application {
  @Override
  public void start(Stage stage) {
    MainView view = new MainView();
    stage.setTitle("PDF 转 OFD");
    stage.setScene(new Scene(view.getRoot(), 980, 640));
    stage.show();
    stage.setOnCloseRequest(e -> {
      view.shutdown();
      Platform.exit();
    });
  }

  public static void main(String[] args) {
    launch(args);
  }
}

