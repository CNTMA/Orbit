package dev.orbitvisual;

import dev.orbitvisual.module.OptimizationModule;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

public final class OrbitVisual implements ClientModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("OrbitVisual");
	private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir();
	private static OptimizationModule optimization;

	@Override
	public void onInitializeClient() {
		optimization = new OptimizationModule(CONFIG_DIR.resolve("orbitvisual-optimization.properties"));
		LOGGER.info("OrbitVisual: optimization enabled={}, hz={}, minFps={}, mode={}",
			optimization.enabled(), optimization.monitorHz(), optimization.minFps(), optimization.mode());
	}

	public static OptimizationModule optimization() { return optimization; }
}