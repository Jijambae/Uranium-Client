package com.example.client.core;

import com.example.TemplateMod;
import com.example.client.module.ModuleManager;
import com.example.client.api.ModuleControl;
import com.example.client.api.ClientTaskQueue;
import com.example.client.bridge.LocalWebSocketBridge;
import com.example.client.event.ClientTickEvent;
import com.example.client.event.EventBus;
import com.example.client.event.ClientEventBridge;
import com.example.client.keybind.KeybindManager;
import com.example.client.config.ConfigManager;
import com.example.client.module.movement.SprintModule;
import com.example.client.module.player.FullbrightModule;
import com.example.client.module.player.AutoRespawnModule;
import com.example.client.module.render.ZoomModule;
import com.example.client.module.render.XrayModule;
import com.example.client.module.hud.CoordinatesHUDModule;
import com.example.client.module.hud.FPSCounterModule;
import com.example.client.module.hud.WatermarkModule;
import com.example.client.module.hud.SpeedDisplayModule;
import com.example.client.module.hud.WorldInfoModule;
import com.example.client.module.hud.ArmorHUDModule;
import com.example.client.module.hud.ActiveModulesHUDModule;
import com.example.client.world.WorldActionCoordinator;
import com.example.client.module.world.AutoMineModule;
import com.example.client.module.world.AdvancedMiningModule;
import com.example.client.module.world.FastBreakModule;
import com.example.client.module.world.AutoToolModule;
import com.example.client.module.world.FastPlaceModule;
import com.example.client.module.world.ScaffoldModule;
import com.example.client.module.world.BuildAssistModule;
import com.example.client.module.world.AutoFarmModule;
import com.example.client.module.world.AutoReplantModule;
import com.example.client.module.world.ChestStealerModule;
import com.example.client.module.world.ContainerSorterModule;
import com.example.client.module.world.WaypointsModule;
import com.example.client.gui.ClickGuiController;
import com.example.client.combat.CombatTargetManager;
import com.example.client.module.combat.CombatSettingsModule;
import com.example.client.module.combat.TargetHUDModule;
import com.example.client.module.combat.KillAuraModule;
import com.example.client.module.combat.AimAssistModule;
import com.example.client.module.combat.AutoClickerModule;
import com.example.client.module.combat.AutoCritModule;
import com.example.client.module.combat.TriggerBotModule;

import com.example.client.module.movement.NoFallModule;
import com.example.client.module.movement.StepModule;
import com.example.client.module.movement.SafeWalkModule;
import com.example.client.module.movement.NoSlowModule;
import com.example.client.module.movement.AutoWalkModule;
import com.example.client.module.movement.ElytraFlyModule;
import com.example.client.module.movement.FreecamModule;

public final class ClientCore {

    private static boolean initialized = false;
    private static final ModuleManager MODULE_MANAGER = new ModuleManager();
    private static final EventBus EVENT_BUS = new EventBus();
    private static final ClientTaskQueue CLIENT_TASK_QUEUE = new ClientTaskQueue();
    private static KeybindManager keybindManager;
    private static ConfigManager configManager;
    private static LocalWebSocketBridge localWebSocketBridge;

    private ClientCore() {
    }

    public static ModuleManager getModuleManager() { return MODULE_MANAGER; }
    /** Stable integration surface; consumers should depend on this interface, not ModuleManager. */
    public static ModuleControl getModuleControl() { return MODULE_MANAGER; }
    public static EventBus getEventBus() { return EVENT_BUS; }
    /** Queue for safely marshaling work from transport/background threads to the client thread. */
    public static ClientTaskQueue getClientTaskQueue() { return CLIENT_TASK_QUEUE; }
    public static KeybindManager getKeybindManager() { return keybindManager; }
    public static ConfigManager getConfigManager() { return configManager; }
    public static LocalWebSocketBridge getLocalWebSocketBridge() { return localWebSocketBridge; }

    public static void initialize() {
        if (initialized) {
            TemplateMod.LOGGER.warn("ClientCore is already initialized.");
            return;
        }

        TemplateMod.LOGGER.info("Initializing ClientCore...");

        ClientEventBridge.register(EVENT_BUS);
        new ClickGuiController(EVENT_BUS);
        EVENT_BUS.register(CombatTargetManager.class, ClientTickEvent.class,
            event -> CombatTargetManager.update(event.client()));
        EVENT_BUS.register(CLIENT_TASK_QUEUE, ClientTickEvent.class, event -> CLIENT_TASK_QUEUE.drain());
        EVENT_BUS.register(MODULE_MANAGER, ClientTickEvent.class, event -> {
            WorldActionCoordinator.beginTick();
            MODULE_MANAGER.tickEnabledModules();
            WorldActionCoordinator.executePending(event.client());
        });
        keybindManager = new KeybindManager(EVENT_BUS, MODULE_MANAGER);
        MODULE_MANAGER.register(new SprintModule());
        MODULE_MANAGER.register(new NoFallModule());
        MODULE_MANAGER.register(new StepModule());
        MODULE_MANAGER.register(new SafeWalkModule());
        MODULE_MANAGER.register(new NoSlowModule());
        MODULE_MANAGER.register(new AutoWalkModule());
        MODULE_MANAGER.register(new ElytraFlyModule());
        MODULE_MANAGER.register(new FreecamModule());
        MODULE_MANAGER.register(new FullbrightModule());
        MODULE_MANAGER.register(new AutoRespawnModule());
        MODULE_MANAGER.register(new ZoomModule());
        MODULE_MANAGER.register(new XrayModule());
        MODULE_MANAGER.register(new CoordinatesHUDModule());
        MODULE_MANAGER.register(new FPSCounterModule());
        MODULE_MANAGER.register(new WatermarkModule());
        MODULE_MANAGER.register(new SpeedDisplayModule());
        MODULE_MANAGER.register(new WorldInfoModule());
        MODULE_MANAGER.register(new ArmorHUDModule());
        MODULE_MANAGER.register(new ActiveModulesHUDModule());
        MODULE_MANAGER.register(new AutoMineModule());
        MODULE_MANAGER.register(new AdvancedMiningModule());
        MODULE_MANAGER.register(new FastBreakModule());
        MODULE_MANAGER.register(new AutoToolModule());
        MODULE_MANAGER.register(new FastPlaceModule());
        MODULE_MANAGER.register(new ScaffoldModule());
        MODULE_MANAGER.register(new BuildAssistModule());
        MODULE_MANAGER.register(new AutoFarmModule());
        MODULE_MANAGER.register(new AutoReplantModule());
        MODULE_MANAGER.register(new ChestStealerModule());
        MODULE_MANAGER.register(new ContainerSorterModule());
        MODULE_MANAGER.register(new WaypointsModule());
        MODULE_MANAGER.register(new CombatSettingsModule());
        MODULE_MANAGER.register(new TargetHUDModule());
        MODULE_MANAGER.register(new KillAuraModule());
        MODULE_MANAGER.register(new AimAssistModule());
        MODULE_MANAGER.register(new AutoClickerModule());
        MODULE_MANAGER.register(new AutoCritModule());
        MODULE_MANAGER.register(new TriggerBotModule());
        configManager = new ConfigManager(MODULE_MANAGER, EVENT_BUS);
        configManager.initialize();
        MODULE_MANAGER.startChangeTracking();
        localWebSocketBridge = new LocalWebSocketBridge(MODULE_MANAGER, CLIENT_TASK_QUEUE);
        localWebSocketBridge.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (localWebSocketBridge != null) localWebSocketBridge.close();
        }, "uranium-control-shutdown"));

        // Future initialization of client managers.

        initialized = true;

        TemplateMod.LOGGER.info(
            "ClientCore initialized successfully."
        );
    }
}
