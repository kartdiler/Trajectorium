package trajectorium.io;

/** Файл сцены повреждён или содержит недопустимые данные. */
public class SceneFormatException extends Exception {
    public SceneFormatException(String message) {
        super(message);
    }

    public SceneFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
