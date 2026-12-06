package trajectorium;

import javafx.animation.AnimationTimer;
import javafx.application.Application;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.scene.Scene;
import javafx.stage.Window;
import org.slf4j.LoggerFactory;
import org.slf4j.Logger;
import trajectorium.command.*;
import trajectorium.i18n.I18n;
import trajectorium.io.WindowStateStore;
import trajectorium.ui.*;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Окно приложения: холст, панели и главный цикл анимации. */
public class Main extends Application {
    public static void main() {
        launch();
    }

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    private static final double MIN_BODY_PX = 2;
    private static final double CLICK_MIN_PX = 20;
    private static final double DRAG_THRESHOLD = 4;

    AppConfig config;
    Simulation simulation;
    CelestialFactory factory;
    Camera camera;
    SceneFileController files;
    CommandHistory history = new CommandHistory(50);
    EnergyMonitor energyMonitor = new EnergyMonitor(2000);
    LogAnalysisController logs;

    BodyInfoPanel infoPanel;
    boolean following = false;
    Celestial trackedBody = null;
    int bodyCounter = 0;

    double pressX, pressY, lastX, lastY;
    boolean dragged = false;

    boolean placing = false;
    boolean placeWasRunning = false;
    double placePressX, placePressY;
    double placeX, placeY;
    double placeEndX, placeEndY;

    @Override
    public void init() {
        config = AppConfig.load(getParameters().getRaw());
        simulation = new Simulation(config.getDt());
        factory = new CelestialFactory(simulation, config.getScale());
        camera = new Camera(config.getScale());
        files = new SceneFileController(simulation, factory, history);
        logs = config.isDiagnostics() ? new LogAnalysisController() : null;
    }

    @Override
    public void start(Stage stage) {
        I18n.setLocale(Locale.forLanguageTag(config.getLanguage()));
        simulation.setSimulationSpeed(config.getSimulationSpeed());
        factory.setTrailMaxPoints(config.getTrailMaxPoints());
        log.info("Запуск {}, сборка {}", AppInfo.describe(), AppInfo.builtAt());

        Canvas canvas = new Canvas();
        GraphicsContext gc = canvas.getGraphicsContext2D();
        Pane canvasHolder = new Pane(canvas);
        canvasHolder.setPrefSize(config.getCanvasWidth(), config.getCanvasHeight());
        canvas.widthProperty().bind(canvasHolder.widthProperty());
        canvas.heightProperty().bind(canvasHolder.heightProperty());

        ReportFileController reports = new ReportFileController(simulation, () -> CanvasSnapshot.png(canvas));

        ControlPanel controlPanel = new ControlPanel(simulation, history, this::buildDefaultScene, files, reports, logs);
        infoPanel = new BodyInfoPanel(simulation, history);
        VBox sideBar = new VBox(controlPanel, infoPanel);
        sideBar.setStyle("-fx-background-color: #222222");

        BorderPane root = new BorderPane();
        root.setStyle("-fx-background-color: black");
        root.setCenter(canvasHolder);
        root.setRight(sideBar);

        simulation.addListener(energyMonitor);
        simulation.addListener(new SimulationListener() {
            @Override
            public void onBodyRemoved(Celestial body) {
                if (body == trackedBody) {
                    log.info("Отслеживаемое тело {} удалено, камера возвращена в центр", body.getName());
                    select(null);
                }
            }

            @Override
            public void onReset() {
                select(null);
                camera.reset();
            }
        });

        buildDefaultScene();

        canvas.setOnMousePressed(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                pressX = lastX = event.getX();
                pressY = lastY = event.getY();
                dragged = false;
            } else if (event.getButton() == MouseButton.SECONDARY) {
                startPlacing(event.getX(), event.getY());
            }
        });

        canvas.setOnMouseDragged(event -> {
            if (event.isSecondaryButtonDown()) {
                if (placing) {
                    placeEndX = camera.toWorldX(event.getX());
                    placeEndY = camera.toWorldY(event.getY());
                }
                return;
            }

            if (!event.isPrimaryButtonDown()) return;
            if (!dragged && Math.hypot(event.getX() - pressX, event.getY() - pressY) < DRAG_THRESHOLD) return;

            dragged = true;
            following = false;
            camera.panByPixels(event.getX() - lastX, event.getY() - lastY);
            lastX = event.getX();
            lastY = event.getY();
        });

        canvas.setOnMouseReleased(event -> {
            if (event.getButton() == MouseButton.SECONDARY && placing) {
                finishPlacing(event.getX(), event.getY(), canvas.getScene().getWindow());
            }
        });

        canvas.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                if (dragged) {
                    dragged = false;
                    return;
                }
                Celestial clicked = findBodyAt(event.getX(), event.getY());
                select(clicked);
                following = clicked != null;
            }
        });

        canvas.setOnScroll(event -> {
            double factor = Math.exp(event.getDeltaY() * 0.003);
            if (following) {
                camera.zoomAt(factor, camera.getViewWidth() / 2, camera.getViewHeight() / 2);
            } else {
                camera.zoomAt(factor, event.getX(), event.getY());
            }
        });

        AnimationTimer timer = new AnimationTimer() {
            @Override
            public void handle(long l) {
                gc.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
                simulation.step();
                render(gc, canvas.getWidth(), canvas.getHeight());
            }
        };

        timer.start();

        UserDirs dirs = UserDirs.resolve(System.getenv(), System.getProperties());
        WindowStateStore windowStore = new WindowStateStore(dirs.windowFile());

        Scene scene = new Scene(root, Color.BLACK);
        stage.setScene(scene);
        stage.setTitle(AppInfo.NAME + " " + AppInfo.version());
        stage.setMaximized(true);
        if (config.isWindowRemember()) {
            windowStore.load().ifPresent(state -> WindowSettings.apply(stage, state));
        }
        stage.setOnHiding(e -> {
            log.info("Приложение закрыто");
            if (config.isWindowRemember()) {
                windowStore.save(WindowSettings.capture(stage));
            }
        });
        stage.show();

        scene.setOnKeyPressed(e -> {
            if (e.isControlDown() && e.getCode() == KeyCode.Z) {
                history.undo();
            } else if (e.isControlDown() && e.getCode() == KeyCode.Y) {
                history.redo();
            } else if (e.isControlDown() && e.getCode() == KeyCode.S) {
                files.save(stage);
            } else if (e.isControlDown() && e.getCode() == KeyCode.O) {
                files.load(stage);
            } else if (e.getCode() == KeyCode.SPACE) {
                history.execute(new SetRunningCommand(simulation, !simulation.isRunning()));
            } else if (e.getCode() == KeyCode.F) {
                fitView();
            } else if (e.getCode() == KeyCode.DIGIT0) {
                following = false;
                camera.reset();
            } else if (e.getCode() == KeyCode.F11) {
                stage.setFullScreen(!stage.isFullScreen());
            } else if (e.getCode() == KeyCode.ESCAPE) {
                cancelPlacing();
            }
        });
    }

    private double bodyRadiusPx(Celestial cel) {
        return Math.max(MIN_BODY_PX, cel.getRealRadius() * camera.getScale());
    }

    private Celestial findBodyAt(double scrX, double scrY) {
        Celestial best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Celestial cel : simulation.getBodies()) {
            double[] p = cel.getPos();

            double dist = Math.hypot(scrX - camera.toScreenX(p[0]), scrY - camera.toScreenY(p[1]));
            if (dist <= Math.max(bodyRadiusPx(cel), CLICK_MIN_PX) && dist < bestDistance) {
                best = cel;
                bestDistance = dist;
            }
        }
        return best;
    }

    private void select(Celestial body) {
        if (body != trackedBody) {
            log.debug("Камера: {}", body == null ? "обзор сцены" : "слежение за " + body.getName());
        }
        trackedBody = body;
        if (body == null) {
            following = false;
        }
        if (infoPanel != null) {
            infoPanel.setBody(body);
        }
    }

    private void fitView() {
        List<Celestial> bodies = simulation.getBodies();
        if (bodies.isEmpty()) return;

        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;

        for (Celestial cel : bodies) {
            double[] p = cel.getPos();
            minX = Math.min(minX, p[0]);
            maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]);
            maxY = Math.max(maxY, p[1]);
        }

        following = false;
        camera.fit(minX, minY, maxX, maxY, 0.1);
    }

    private void render(GraphicsContext gc, double w, double h) {
        camera.setViewSize(w, h);
        if (following && trackedBody != null) {
            double[] p = trackedBody.getPos();
            camera.centerOn(p[0], p[1]);
        }

        gc.setFill(Color.BLACK);
        gc.fillRect(0, 0, w, h);

        for (Celestial cel : simulation.getBodies()) {
            var points = cel.getTrail().getPoints();
            int total = points.size();
            int i = 0;

            gc.setFill(cel.getColor());
            for (double[] point : points) {
                double sx = camera.toScreenX(point[0]);
                double sy = camera.toScreenY(point[1]);

                double opacity = total > 1 ? (double) i / (total - 1) : 1.0;
                gc.setGlobalAlpha(opacity * 0.6);
                gc.fillOval(sx - 1, sy - 1, 2, 2);
                i++;
            }
        }
        gc.setGlobalAlpha(1.0);

        for (Celestial cel : simulation.getBodies()) {
            double[] p = cel.getPos();
            double cx = camera.toScreenX(p[0]);
            double cy = camera.toScreenY(p[1]);
            double r = bodyRadiusPx(cel);
            gc.setFill(cel.getColor());
            gc.fillOval(cx - r, cy - r, 2 * r, 2 * r);
        }

        if (trackedBody != null) {
            double[] p = trackedBody.getPos();
            double r = bodyRadiusPx(trackedBody) + 4;
            gc.setStroke(Color.WHITE);
            gc.strokeOval(camera.toScreenX(p[0]) - r, camera.toScreenY(p[1]) - r, 2 * r, 2 * r);
        }

        if (placing) {
            drawPlacement(gc);
        }
    }

    private String speedHint(double x, double y) {
        Celestial heaviest = null;
        for (Celestial c : simulation.getBodies()) {
            if (heaviest == null || c.getMass() > heaviest.getMass()) {
                heaviest = c;
            }
        }
        if (heaviest == null) {
            return "";
        }

        double[] p = heaviest.getPos();
        double r = Math.hypot(x - p[0], y - p[1]);
        return I18n.format("hint.circular",
                heaviest.getName(), CelestialFactory.circularVelocity(heaviest.getMass(), r));
    }

    private void buildDefaultScene() {
        Celestial Sun = factory.createStar(I18n.get("body.sun"), 1, 0, 0, 20, Color.YELLOW);
        Celestial Mercury = factory.createOrbiting(I18n.get("body.mercury"), 1.66e-7, Sun, 0.39, 1,
                Color.GRAY, true);
        Celestial Venus = factory.createOrbiting(I18n.get("body.venus"), 2.45e-6, Sun, 0.72, 1.7,
                Color.LIGHTYELLOW, true);
        Celestial Earth = factory.createOrbiting(I18n.get("body.earth"), 3.003e-6, Sun, 1, 1.8,
                Color.BLUE, true);
        Celestial Mars = factory.createOrbiting(I18n.get("body.mars"), 3.23e-7, Sun, 1.52, 1.4,
                Color.INDIANRED, true);
        Celestial Jupiter = factory.createOrbiting(I18n.get("body.jupiter"), 9.55e-4, Sun, 5.2, 3,
                Color.ORANGERED, true);
        Celestial Saturn = factory.createOrbiting(I18n.get("body.saturn"), 2.86e-4, Sun, 9.54, 2.6,
                Color.NAVAJOWHITE, true);
        Celestial Uranus = factory.createOrbiting(I18n.get("body.uranus"), 4.36e-5, Sun, 19.2, 2.4,
                Color.LIGHTCYAN, true);
        Celestial Neptune = factory.createOrbiting(I18n.get("body.neptune"), 5.15e-5, Sun, 30.1, 2.8,
                Color.DEEPSKYBLUE, true);
    }

    private void drawPlacement(GraphicsContext gc) {
        double sx = camera.toScreenX(placeX);
        double sy = camera.toScreenY(placeY);
        double ex = camera.toScreenX(placeEndX);
        double ey = camera.toScreenY(placeEndY);

        gc.setStroke(Color.LIGHTGREEN);
        gc.setFill(Color.LIGHTGREEN);
        gc.setLineWidth(1.5);
        gc.strokeOval(sx - 4, sy - 4, 8, 8);
        gc.strokeLine(sx, sy, ex, ey);

        double length = Math.hypot(ex - sx, ey - sx);
        if (length > 6) {
            double angle = Math.atan2(ey - sy, ex - sx);
            double head = 10;
            gc.fillPolygon(
                    new double[]{ex, ex - head * Math.cos(angle - 0.4), ex - head * Math.cos(angle + 0.4)},
                    new double[]{ey, ey - head * Math.sin(angle - 0.4), ey - head * Math.sin(angle + 0.4)},
                    3
            );
        }

        double[] v = DragVelocity.velocity(placeX, placeY, placeEndX, placeEndY);
        double speed = Math.hypot(v[0], v[1]);
        gc.fillText(I18n.format("placement.speed", speed, speed * BodyInfo.AU_YEAR_TO_KM_S),
                ex + 12, ey - 8);
        gc.setLineWidth(1);
    }

    private void startPlacing(double scrX, double scrY) {
        placing = true;
        placeWasRunning = simulation.isRunning();
        if (placeWasRunning) {
            simulation.pause();
        }
        placePressX = scrX;
        placePressY = scrY;
        placeX = placeEndX = camera.toWorldX(scrX);
        placeY = placeEndY = camera.toWorldY(scrY);
    }

    private void cancelPlacing() {
        if (!placing) {
            return;
        }
        placing = false;
        if (placeWasRunning) {
            simulation.play();
        }
    }

    private void finishPlacing(double scrX, double scrY, Window owner) {
        double[] v = {0, 0};
        if (Math.hypot(scrX - placePressX, scrY - placePressY) >= DRAG_THRESHOLD) {
            v = DragVelocity.velocity(placeX, placeY, placeEndX, placeEndY);
        }
        try {
            showNewBodyDialog(owner, placeX, placeY, v[0], v[1]);
        } finally {
            placing = false;
            if (placeWasRunning) {
                simulation.play();
            }
        }
    }

    private void showNewBodyDialog(Window owner, double x, double y, double vx, double vy) {
        NewBodyDialog.show(owner, x, y, vx, vy, I18n.format("body.default", bodyCounter + 1),
                        speedHint(x, y), radiusPx -> placementError(x, y, radiusPx))
                .ifPresent(d -> {
                    history.execute(new AddBodyCommand(simulation, () ->
                            factory.createFree(d.name(), d.mass(), d.unit(), x, y,
                                    d.vx(), d.vy(), d.radius(), d.color())));
                    bodyCounter++;
                });
    }

    private String placementError(double x, double y, double radiusPx) {
        double realRadius = radiusPx / config.getScale();
        Optional<Celestial> hit = Placement.findOverlap(simulation.getBodies(), x, y, realRadius);
        if (hit.isEmpty()) {
            return null;
        }

        double[] p = hit.get().getPos();
        return I18n.format("dialog.new.overlap", hit.get().getName(),
                Math.hypot(x - p[0], y - p[1]) , hit.get().getRealRadius() + realRadius);
    }
}