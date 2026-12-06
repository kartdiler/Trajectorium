package trajectorium.report;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Выводит отчёт в одном формате (шаблон «Стратегия»). Данные уже посчитаны
 * в {@link ReportData}, рендерер только оформляет их.
 */
public interface ReportRenderer {

    /**
     * Записывает отчёт в поток. Поток не закрывается.
     *
     * @throws IOException если запись не удалась
     */
    void render(ReportData data, OutputStream out) throws IOException;

    /** Расширение файла без точки: {@code xlsx}, {@code docx}, {@code txt}, {@code csv}. */
    String extension();

    /** Имя файла по умолчанию с отметкой времени. */
    default String defaultFileName(LocalDateTime time) {
        return "trajectorium-report-" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmm").format(time)
                + "." + extension();
    }
}
