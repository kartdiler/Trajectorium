package trajectorium.io;

import java.util.List;

/** Содержимое файла сцены. */
public record SceneData(int version, String integrator, double simulationSpeed, List<BodyData> bodies) {
    public static final int CURRENT_VERSION = 1;
}
