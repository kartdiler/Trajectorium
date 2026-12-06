package trajectorium.ui;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import javafx.util.StringConverter;
import trajectorium.CelestialFactory.MassUnit;
import trajectorium.Limits;
import trajectorium.i18n.I18n;
import trajectorium.text.QuantityParser;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.DoubleFunction;

/** Диалог нового тела с проверкой ввода. */
public final class NewBodyDialog {
    private NewBodyDialog() {}

    public record Result(String name, double mass, MassUnit unit,
                         double vx, double vy, int radius, Color color) {}

    public static Optional<Result> show(Window owner, double x, double y, double vx0, double vy0,
                                        String defaultName, String speedHint, DoubleFunction<String> placementCheck) {
        Dialog<Result> dialog = new Dialog<Result>();
        dialog.initOwner(owner);
        dialog.setTitle(I18n.get("dialog.new.title"));
        dialog.setHeaderText(I18n.format("dialog.new.header", x, y));

        ButtonType addType = new ButtonType(I18n.get("dialog.new.add"), ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelType = new ButtonType(I18n.get("dialog.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(addType, cancelType);

        TextField name = new TextField(defaultName);
        TextField mass = new TextField("1");
        ComboBox<MassUnit> unit = new ComboBox<MassUnit>(FXCollections.observableArrayList(MassUnit.values()));
        unit.setValue(MassUnit.EARTH_MASSES);
        unit.setConverter(new StringConverter<MassUnit>() {
            @Override
            public String toString(MassUnit massUnit) {
                return massUnit == null ? "" : unitLabel(massUnit);
            }

            @Override
            public MassUnit fromString(String s) {
                return null;
            }
        });

        TextField vx = new TextField(fmt(vx0));
        TextField vy = new TextField(fmt(vy0));
        Spinner<Integer> radius = new Spinner<Integer>(1, 50, 4);
        ColorPicker color = new ColorPicker(Color.LIGHTGREEN);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(14));
        grid.addRow(0, new Label(I18n.get("dialog.new.name")), name);
        grid.addRow(1, new Label(I18n.get("dialog.new.mass")), mass, unit);
        grid.addRow(2, new Label(I18n.get("dialog.new.vx")), vx);
        grid.addRow(3, new Label(I18n.get("dialog.new.vy")), vy);
        grid.addRow(4, new Label(I18n.get("dialog.new.radius")), radius);
        grid.addRow(5, new Label(I18n.get("dialog.new.color")), color);

        if (!speedHint.isEmpty()) {
            grid.add(new Label(speedHint), 0, 6, 3, 1);
        }

        Label formats = new Label(I18n.get("dialog.new.hint"));
        formats.setStyle("-fx-text-fill: gray;");
        grid.add(formats, 0, 7, 3, 1);

        Label overlap = new Label();
        overlap.setStyle("-fx-text-fill: #c62828");
        overlap.setWrapText(true);
        overlap.setMaxWidth(420);
        grid.add(overlap, 0, 8, 3, 1);

        dialog.getDialogPane().setContent(grid);

        Node addButton = dialog.getDialogPane().lookupButton(addType);
        Runnable validate = () -> {
            boolean nameOk = InputParser.isValidName(name.getText());

            MassUnit chosen = unit.getValue();
            boolean massOk = QuantityParser.parseMass(mass.getText())
                    .map(m -> (m.unit() != null ? m.unit() : chosen).toSolarMasses(m.value()))
                    .filter(v -> v > 0 && v <= Limits.MAX_ABS)
                    .isPresent();
            boolean vxOk = velocityOk(vx.getText());
            boolean vyOk = velocityOk(vy.getText());

            String overlapMessage = placementCheck.apply(radius.getValue());
            overlap.setText(overlapMessage == null ? "" : overlapMessage);

            mark(name, nameOk);
            mark(mass, massOk);
            mark(vx, vxOk);
            mark(vy, vyOk);
            addButton.setDisable(!(nameOk && massOk && vxOk && vyOk) || overlapMessage != null);
        };

        for (TextField f : List.of(name, mass, vx, vy)) {
            f.textProperty().addListener((obs, old, now) -> validate.run());
        }
        unit.valueProperty().addListener((obs, old, now) -> validate.run());
        radius.valueProperty().addListener((obs, old, now) -> validate.run());
        validate.run();

        dialog.setResultConverter(button -> {
            if (button != addType){
                return null;
            }

            QuantityParser.Mass m = QuantityParser.parseMass(mass.getText()).orElseThrow();
            return new Result(
                    name.getText().trim(),
                    m.value(),
                    m.unit() != null ? m.unit() : unit.getValue(),
                    QuantityParser.parseVelocity(vx.getText()).getAsDouble(),
                    QuantityParser.parseVelocity(vy.getText()).getAsDouble(),
                    radius.getValue(),
                    color.getValue()
            );
        });

        return dialog.showAndWait();
    }

    private static void mark(TextField field, boolean ok) {
        field.setStyle(ok ? "" : "-fx-border-color: red;");
    }

    private static String unitLabel(MassUnit u) {
        return switch (u) {
            case SOLAR_MASSES -> I18n.get("unit.solar");
            case EARTH_MASSES -> I18n.get("unit.earth");
            case KILOGRAMS -> I18n.get("unit.kg");
        };
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.4f", v);
    }

    private static boolean velocityOk(String text) {
        OptionalDouble v = QuantityParser.parseVelocity(text);
        return v.isPresent() && Math.abs(v.getAsDouble()) <= Limits.MAX_ABS;
    }
}
