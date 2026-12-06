package trajectorium;

/**
 * Подписчик на события {@link Simulation} (шаблон «Наблюдатель»). Реализуйте только нужные
 * методы: остальные ничего не делают. События приходят в потоке анимации, поэтому обработчики
 * должны быть быстрыми; ошибка в одном подписчике не мешает остальным.
 */
public interface SimulationListener {

    /** Один раз за кадр, после физических шагов. */
    default void onStep(Simulation sim) {}

    /** Тело добавлено в сцену. */
    default void onBodyAdded(Celestial body) {}

    /** Тело удалено из сцены (в том числе при столкновении). */
    default void onBodyRemoved(Celestial body) {}

    /** Произошло столкновение: меньшее тело удалено, большее осталось. */
    default void onCollision(Celestial removed, Celestial stayed) {}

    /** Симуляция поставлена на паузу или продолжена. */
    default void onRunningChanged(boolean running) {}

    /** Сцена очищена. */
    default void onReset() {}

    /** Изменилась скорость симуляции (только если значение действительно изменилось). */
    default void onSpeedChanged(double speed) {}

    /** Сменился метод интегрирования. */
    default void onIntegratorChanged(Integrator integrator) {}
}
