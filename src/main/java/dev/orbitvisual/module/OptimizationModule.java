package dev.orbitvisual.module;

import sky.core.Optimization;

import java.nio.file.Path;

/** Обёртка над Skycore Optimization: при создании сразу ставит максимум FPS. */
public final class OptimizationModule {
	private static final Optimization SOURCE = Optimization.INSTANCE;
	public static final int MIN_HZ = Math.round(SOURCE.monitorHz.getMin()), MAX_HZ = Math.round(SOURCE.monitorHz.getMax());
	public static final int MIN_FPS = Math.round(SOURCE.minFps.getMin()), MAX_FPS = Math.round(SOURCE.minFps.getMax());

	public enum Mode {
		PERFORMANCE, SMOOTH;
		public final String label = Optimization.INSTANCE.mode.getModes()[ordinal()];
	}

	public OptimizationModule(Path config) {
		forceMaxPerformance();
	}

	private void forceMaxPerformance() {
		// 1. Включаем "Авто Гц" (как на скрине - зелёный)
		SOURCE.autoDetect.setEnabled(true);

		// 2. Ставим Мин. FPS на максимум (240)
		SOURCE.minFps.setClamped(MAX_FPS);

		// 3. Выбираем режим "Производительность"
		SOURCE.mode.select(Mode.PERFORMANCE.label);

		// 4. Включаем сам модуль
		SOURCE.setEnabled(true);
	}

	public boolean enabled() { return SOURCE.isEnabled(); }
	public boolean autoDetect() { return SOURCE.autoDetect.isEnabled(); }
	public int monitorHz() { return Math.round(SOURCE.monitorHz.getCurrent()); }
	public int minFps() { return Math.round(SOURCE.minFps.getCurrent()); }
	public Mode mode() { return SOURCE.mode.getIndex() == Mode.SMOOTH.ordinal() ? Mode.SMOOTH : Mode.PERFORMANCE; }
}