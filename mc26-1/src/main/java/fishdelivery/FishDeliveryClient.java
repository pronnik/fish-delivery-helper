package fishdelivery;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public class FishDeliveryClient implements ClientModInitializer {
	public static final Logger LOG = LoggerFactory.getLogger("FishDeliveryHelper");
	private static ModConfig config;

	public static ModConfig config() {
		return config;
	}

	public static void setEnabled(boolean on) {
		config.enabled = on;
		config.save();
		if (!on) ClickTasks.cancel();
		Messages.chat(Component.translatable(on ? "fishdelivery.enabled" : "fishdelivery.disabled"));
	}

	@Override
	public void onInitializeClient() {
		config = ModConfig.load();
		Deliveries.reloadPatterns(config);
		Deliveries.load();

		ScreenFeatures.register();
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("fishdeliveryhelper", "deliveries"),
				(graphics, deltaTracker) -> DeliveryHud.render(graphics));
		ClientTickEvents.END_CLIENT_TICK.register(ClickTasks::tick);
		ClientTickEvents.END_CLIENT_TICK.register(FishingSounds::tick);
		UseItemCallback.EVENT.register(FishingSounds::onUseItem);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> registerCommands(dispatcher));
	}

	private static void registerCommands(CommandDispatcher<FabricClientCommandSource> d) {
		d.register(literal("fdh")
				.executes(FishDeliveryClient::list)
				.then(literal("on").executes(ctx -> {
					setEnabled(true);
					return 1;
				}))
				.then(literal("off").executes(ctx -> {
					setEnabled(false);
					return 1;
				}))
				.then(literal("toggle").executes(ctx -> {
					setEnabled(!config.enabled);
					return 1;
				}))
				.then(literal("list").executes(FishDeliveryClient::list))
				.then(literal("clear").executes(ctx -> {
					Deliveries.clear();
					reply(ctx, Component.translatable("fishdelivery.cmd.cleared"));
					return 1;
				}))
				.then(literal("add")
						.then(argument("count", IntegerArgumentType.integer(1, 100000))
								.then(argument("name", StringArgumentType.greedyString()).executes(ctx -> {
									String name = StringArgumentType.getString(ctx, "name");
									int count = IntegerArgumentType.getInteger(ctx, "count");
									Deliveries.add(name, count);
									reply(ctx, Component.translatable("fishdelivery.cmd.added", name, count));
									return 1;
								}))))
				.then(literal("remove")
						.then(argument("name", StringArgumentType.greedyString()).executes(ctx -> {
							String name = StringArgumentType.getString(ctx, "name");
							reply(ctx, Component.translatable(Deliveries.remove(name)
									? "fishdelivery.cmd.removed" : "fishdelivery.cmd.notfound", name));
							return 1;
						})))
				.then(literal("hud").executes(ctx -> {
					config.hudEnabled = !config.hudEnabled;
					config.save();
					reply(ctx, Component.translatable(config.hudEnabled ? "fishdelivery.cmd.hud.on" : "fishdelivery.cmd.hud.off"));
					return 1;
				}))
				.then(literal("hudpos")
						.then(argument("x", IntegerArgumentType.integer(0))
								.then(argument("y", IntegerArgumentType.integer(0)).executes(ctx -> {
									config.hudX = IntegerArgumentType.getInteger(ctx, "x");
									config.hudY = IntegerArgumentType.getInteger(ctx, "y");
									config.save();
									reply(ctx, Component.translatable("fishdelivery.cmd.hudpos", config.hudX, config.hudY));
									return 1;
								}))))
				.then(literal("highlight").executes(ctx -> {
					config.highlight = !config.highlight;
					config.save();
					reply(ctx, Component.translatable(config.highlight ? "fishdelivery.cmd.highlight.on" : "fishdelivery.cmd.highlight.off"));
					return 1;
				}))
				.then(literal("debug").executes(ctx -> {
					config.debug = !config.debug;
					config.save();
					reply(ctx, Component.translatable(config.debug ? "fishdelivery.cmd.debug.on" : "fishdelivery.cmd.debug.off"));
					return 1;
				}))
				.then(literal("mutefishing")
						.executes(ctx -> setMute(ctx, !config.muteOthersFishing))
						.then(literal("on").executes(ctx -> setMute(ctx, true)))
						.then(literal("off").executes(ctx -> setMute(ctx, false)))
						.then(literal("list").executes(ctx -> {
							reply(ctx, Component.literal("Глушатся звуки: " + String.join(", ", config.fishingSounds)));
							return 1;
						}))
						.then(literal("add").then(argument("sound", StringArgumentType.greedyString()).executes(ctx -> {
							String id = normalizeSound(StringArgumentType.getString(ctx, "sound"));
							if (!config.fishingSounds.contains(id)) config.fishingSounds.add(id);
							config.save();
							reply(ctx, Component.literal("Добавлен звук: " + id));
							return 1;
						})))
						.then(literal("remove").then(argument("sound", StringArgumentType.greedyString()).executes(ctx -> {
							String id = normalizeSound(StringArgumentType.getString(ctx, "sound"));
							boolean removed = config.fishingSounds.remove(id);
							config.save();
							reply(ctx, Component.literal((removed ? "Убран звук: " : "Нет в списке: ") + id));
							return 1;
						}))))
				.then(literal("soundlog").executes(ctx -> {
					FishingSounds.soundLog = !FishingSounds.soundLog;
					FishingSounds.resetLog();
					reply(ctx, Component.literal(FishingSounds.soundLog
							? "Лог звуков включён: каждый новый звук от сервера будет один раз написан в чат. Выключить: /fdh soundlog"
							: "Лог звуков выключен."));
					return 1;
				}))
				.then(literal("reload").executes(ctx -> {
					config = ModConfig.load();
					Deliveries.reloadPatterns(config);
					reply(ctx, Component.translatable("fishdelivery.cmd.reloaded"));
					return 1;
				})));
	}

	private static int setMute(CommandContext<FabricClientCommandSource> ctx, boolean on) {
		config.muteOthersFishing = on;
		config.save();
		reply(ctx, Component.literal(on
				? "Звуки рыбалки других игроков заглушены. Свои звуки слышны."
				: "Звуки рыбалки других игроков снова слышны."));
		return 1;
	}

	private static String normalizeSound(String raw) {
		String id = raw.trim().toLowerCase(java.util.Locale.ROOT);
		return id.contains(":") ? id : "minecraft:" + id;
	}

	private static int list(CommandContext<FabricClientCommandSource> ctx) {
		if (Deliveries.isEmpty()) {
			reply(ctx, Component.translatable("fishdelivery.cmd.list.empty"));
			return 1;
		}
		Map<String, Integer> have = Deliveries.countInInventory();
		reply(ctx, Component.translatable("fishdelivery.cmd.list.header"));
		for (Map.Entry<String, Deliveries.Need> e : Deliveries.needs().entrySet()) {
			int h = have.getOrDefault(e.getKey(), 0);
			int n = e.getValue().count;
			int color = DeliveryHud.colorFor(h, n) & 0xFFFFFF;
			ctx.getSource().sendFeedback(Component.literal(" • " + e.getValue().name + "  " + Math.min(h, n) + "/" + n)
					.withStyle(s -> s.withColor(color)));
		}
		return 1;
	}

	private static void reply(CommandContext<FabricClientCommandSource> ctx, Component msg) {
		ctx.getSource().sendFeedback(Messages.prefixed(msg));
	}
}
