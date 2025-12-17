package com.vibe.pdf2ofd;

import javafx.application.Platform;
import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.input.DragEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.*;
import java.util.stream.Collectors;

public class MainView {
  private final BorderPane root = new BorderPane();
  private final ObservableList<JobRow> jobs = FXCollections.observableArrayList();
  private final TableView<JobRow> table = new TableView<>();
  private final ExecutorService executor;
  private final IntegerProperty parallelism = new SimpleIntegerProperty(Math.max(2, Runtime.getRuntime().availableProcessors()));
  private final ObjectProperty<Path> outputDir = new SimpleObjectProperty<>(Path.of(System.getProperty("user.home"), "PDF2OFD"));
  private final Label outDirLabel = new Label(outputDir.get().toString());

  public MainView() {
    executor = new ThreadPoolExecutor(parallelism.get(), parallelism.get(), 60, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> {
      Thread t = new Thread(r);
      t.setDaemon(true);
      t.setName("pdf2ofd-worker");
      return t;
    });
    parallelism.addListener((obs, o, n) -> ((ThreadPoolExecutor) executor).setCorePoolSize(n.intValue()));

    buildTopBar();
    buildTable();
    root.setPadding(new Insets(10));
    root.setCenter(table);
    root.setOnDragOver(this::onDragOver);
    root.setOnDragDropped(this::onDragDropped);
  }

  public Parent getRoot() { return root; }

  private void buildTopBar() {
    Button pickFiles = new Button("选择PDF文件");
    pickFiles.setOnAction(e -> selectFiles(root.getScene().getWindow()));

    Button pickOutput = new Button("选择输出目录");
    pickOutput.setOnAction(e -> selectOutput(root.getScene().getWindow()));

    Button start = new Button("开始转换");
    start.setOnAction(e -> startAllPending());

    Button cancelSel = new Button("取消选中");
    cancelSel.setOnAction(e -> cancelSelected());

    Slider parallelSlider = new Slider(1, Math.max(2, Runtime.getRuntime().availableProcessors() * 2), parallelism.get());
    parallelSlider.valueProperty().addListener((obs, o, n) -> parallelism.set(n.intValue()));
    Label parallelLabel = new Label();
    parallelLabel.textProperty().bind(parallelism.asString("并发任务：%d"));

    HBox spacer = new HBox();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    outDirLabel.setStyle("-fx-text-fill: #555;");

    HBox bar = new HBox(10, pickFiles, pickOutput, start, cancelSel, parallelLabel, parallelSlider, spacer, new Label("输出："), outDirLabel);
    bar.setPadding(new Insets(0, 0, 10, 0));
    root.setTop(bar);
  }

  private void buildTable() {
    table.setItems(jobs);
    table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

    TableColumn<JobRow, String> nameCol = new TableColumn<>("文件名");
    nameCol.setCellValueFactory(c -> c.getValue().nameProperty());

    TableColumn<JobRow, String> sizeCol = new TableColumn<>("大小");
    sizeCol.setCellValueFactory(c -> c.getValue().sizeDisplayProperty());

    TableColumn<JobRow, String> statusCol = new TableColumn<>("状态");
    statusCol.setCellValueFactory(c -> c.getValue().statusProperty());

    TableColumn<JobRow, Double> progCol = new TableColumn<>("进度");
    progCol.setCellValueFactory(c -> c.getValue().progressProperty().asObject());
    progCol.setCellFactory(tc -> new ProgressBarTableCell());

    TableColumn<JobRow, String> msgCol = new TableColumn<>("信息");
    msgCol.setCellValueFactory(c -> c.getValue().messageProperty());

    table.getColumns().addAll(nameCol, sizeCol, statusCol, progCol, msgCol);
    table.setPlaceholder(new Label("拖拽或选择PDF加入队列，支持批量转换"));
  }

  private void selectFiles(Window owner) {
    FileChooser chooser = new FileChooser();
    chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf"));
    List<File> files = chooser.showOpenMultipleDialog(owner);
    if (files != null) addFiles(files);
  }

  private void selectOutput(Window owner) {
    DirectoryChooser chooser = new DirectoryChooser();
    File dir = chooser.showDialog(owner);
    if (dir != null) {
      outputDir.set(dir.toPath());
      outDirLabel.setText(outputDir.get().toString());
    }
  }

  private void addFiles(List<File> files) {
    List<File> pdfs = files.stream().filter(f -> f.getName().toLowerCase().endsWith(".pdf")).collect(Collectors.toList());
    for (File f : pdfs) {
      if (f.length() > 100L * 1024 * 1024) {
        alert("文件过大", "超过100MB：" + f.getName());
        continue;
      }
      jobs.add(JobRow.pending(f.toPath(), outputDir.get()));
    }
  }

  private void startAllPending() {
    for (JobRow job : jobs) {
      if (job.getState() == JobRow.State.PENDING) startJob(job);
    }
  }

  private void startJob(JobRow job) {
    job.start();
    Future<?> future = executor.submit(() -> {
      try {
        PdfToOfdService.convert(job.getSrc(), job.getDst());
        Platform.runLater(job::succeed);
      } catch (Exception ex) {
        Platform.runLater(() -> job.fail(ex.getMessage()));
      }
    });
    job.setFuture(future);
  }

  private void cancelSelected() {
    for (JobRow job : table.getSelectionModel().getSelectedItems()) {
      job.cancel();
    }
  }

  private void onDragOver(DragEvent e) {
    if (e.getDragboard().hasFiles()) {
      e.acceptTransferModes(TransferMode.COPY);
      e.consume();
    }
  }

  private void onDragDropped(DragEvent e) {
    var db = e.getDragboard();
    if (db.hasFiles()) {
      addFiles(db.getFiles());
      e.setDropCompleted(true);
      e.consume();
    }
  }

  private void alert(String title, String msg) {
    Alert a = new Alert(Alert.AlertType.WARNING, msg, ButtonType.OK);
    a.setTitle(title);
    a.showAndWait();
  }

  public void shutdown() { executor.shutdownNow(); }

  static class JobRow {
    enum State { PENDING, RUNNING, DONE, ERROR, CANCELED }
    private final Path src;
    private final Path dst;
    private final StringProperty name = new SimpleStringProperty();
    private final StringProperty sizeDisplay = new SimpleStringProperty();
    private final StringProperty status = new SimpleStringProperty("待处理");
    private final DoubleProperty progress = new SimpleDoubleProperty(0);
    private final StringProperty message = new SimpleStringProperty("");
    private volatile Future<?> future;
    private State state = State.PENDING;

    private JobRow(Path src, Path dst) {
      this.src = src;
      this.dst = dst;
      this.name.set(src.getFileName().toString());
      this.sizeDisplay.set(humanSize(src.toFile().length()));
    }
    static JobRow pending(Path src, Path outDir) {
      String base = src.getFileName().toString();
      if (base.toLowerCase().endsWith(".pdf")) base = base.substring(0, base.length()-4);
      Path dst = outDir.resolve(base + ".ofd");
      return new JobRow(src, dst);
    }
    void start() { state = State.RUNNING; status.set("处理中"); progress.set(ProgressBar.INDETERMINATE_PROGRESS); message.set(""); }
    void succeed() { state = State.DONE; status.set("完成"); progress.set(1.0); message.set("输出：" + dst); }
    void fail(String msg) { state = State.ERROR; status.set("失败"); progress.set(0); message.set(msg == null ? "未知错误" : msg); }
    void cancel() { if (future != null) future.cancel(true); state = State.CANCELED; status.set("已取消"); progress.set(0); }
    State getState() { return state; }
    Path getSrc() { return src; }
    Path getDst() { return dst; }
    void setFuture(Future<?> f) { this.future = f; }
    StringProperty nameProperty() { return name; }
    StringProperty sizeDisplayProperty() { return sizeDisplay; }
    StringProperty statusProperty() { return status; }
    DoubleProperty progressProperty() { return progress; }
    StringProperty messageProperty() { return message; }
    private static String humanSize(long bytes) {
      double b = bytes;
      if (b < 1024) return String.format("%d B", bytes);
      b /= 1024; if (b < 1024) return String.format("%.1f KB", b);
      b /= 1024; if (b < 1024) return String.format("%.1f MB", b);
      b /= 1024; return String.format("%.1f GB", b);
    }
  }

  static class ProgressBarTableCell extends TableCell<JobRow, Double> {
    private final ProgressBar bar = new ProgressBar(0);
    @Override protected void updateItem(Double v, boolean empty) {
      super.updateItem(v, empty);
      if (empty || v == null) { setGraphic(null); }
      else { bar.setProgress(v); setGraphic(bar); }
    }
  }
}
