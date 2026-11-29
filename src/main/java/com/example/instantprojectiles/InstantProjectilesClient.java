package com.example.instantprojectiles;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;

/**
 * Instant Projectiles (solo cliente).
 *
 * Idea: en el momento en que usas una perla, bola de viento, etc., el cliente crea
 * un proyectil temporal y lo lanza con la misma fisica que el vanilla. Cuando el
 * servidor manda el proyectil real, el temporal se borra y el real toma su lugar.
 * El servidor sigue decidiendo colisiones, teletransporte y danio: esto es solo visual.
 *
 * Los items y las entidades se buscan por su id de registro ("ender_pearl", etc.) en vez de
 * usar las constantes Items.X / EntityType.X, porque esos nombres cambian entre versiones.
 */
public final class InstantProjectilesClient implements ClientModInitializer {

	/** Si el servidor no confirma el proyectil en este tiempo, el temporal se borra (20 ticks = 1 s). */
	private static final int MAX_LIFETIME_TICKS = 20;

	/** Datos de lanzamiento (valores del vanilla). La clave es el id del item, que coincide con el de la entidad. */
	private record Spec(float yOffset, float power, double eyeOffset) {
	}

	private static final Map<String, Spec> SPECS = Map.of(
			"ender_pearl", new Spec(0.0F, 1.5F, 0.1),
			"snowball", new Spec(0.0F, 1.5F, 0.1),
			"egg", new Spec(0.0F, 1.5F, 0.1),
			"wind_charge", new Spec(0.0F, 1.5F, 0.0),
			"experience_bottle", new Spec(-20.0F, 0.7F, 0.1));

	private record Pending(Projectile projectile, EntityType<?> type, int spawnTick) {
	}

	/** Solo se toca desde el hilo del cliente. */
	private static final List<Pending> PENDING = new ArrayList<>();

	private static final Map<String, EntityType<?>> ENTITY_TYPES = new HashMap<>();

	private static int clientTicks = 0;

	/** Los temporales usan ids negativos para no chocar nunca con los ids del servidor. */
	private static int nextTempId = -1;

	@Override
	public void onInitializeClient() {
		// 1) Al usar un item: crear el proyectil temporal.
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (level instanceof ClientLevel clientLevel && player == Minecraft.getInstance().player) {
				predict(clientLevel, player, hand);
			}
			return InteractionResult.PASS; // nunca bloqueamos el uso real
		});

		// 2) Cuando llega un proyectil real tuyo: borrar el temporal del mismo tipo.
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity.getId() < 0 || !(entity instanceof Projectile real)) {
				return; // es un temporal nuestro, o no es un proyectil
			}
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || real.getOwner() != mc.player) {
				return;
			}
			replaceOldestPending(real.getType());
		});

		// 3) Limpieza: temporales caducados, ya eliminados o de otro mundo.
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			clientTicks++;
			PENDING.removeIf(p -> {
				Projectile entity = p.projectile();
				boolean stale = entity.isRemoved()
						|| entity.level() != mc.level
						|| clientTicks - p.spawnTick() > MAX_LIFETIME_TICKS;
				if (stale && !entity.isRemoved()) {
					entity.discard();
				}
				return stale;
			});
		});
	}

	private static void predict(ClientLevel level, Player player, InteractionHand hand) {
		Minecraft mc = Minecraft.getInstance();

		// En un mundo de un jugador no hay latencia que ocultar.
		if (mc.getSingleplayerServer() != null || player.isSpectator()) {
			return;
		}

		ItemStack stack = player.getItemInHand(hand);
		var itemKey = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (!"minecraft".equals(itemKey.getNamespace())) {
			return;
		}
		String id = itemKey.getPath();

		Spec spec = SPECS.get(id);
		if (spec == null || player.getCooldowns().isOnCooldown(stack)) {
			return; // item no soportado, o en cooldown (el servidor tampoco lo lanzaria)
		}

		EntityType<?> type = entityTypeFor(id);
		if (type == null) {
			return;
		}

		Entity created = type.create(level, EntitySpawnReason.TRIGGERED);
		if (!(created instanceof Projectile projectile)) {
			return;
		}

		projectile.setId(nextTempId--);
		projectile.setOwner(player);
		projectile.setPos(player.getX(), player.getEyeY() - spec.eyeOffset(), player.getZ());
		// Sin imprecision (0.0F) para que el cambio al proyectil real se note lo menos posible.
		projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), spec.yOffset(), spec.power(), 0.0F);

		level.addEntity(projectile);
		PENDING.add(new Pending(projectile, type, clientTicks));
	}

	/** Busca el tipo de entidad por su id en el registro (se guarda en cache). */
	private static EntityType<?> entityTypeFor(String id) {
		EntityType<?> cached = ENTITY_TYPES.get(id);
		if (cached != null) {
			return cached;
		}
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			var key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
			if ("minecraft".equals(key.getNamespace()) && id.equals(key.getPath())) {
				ENTITY_TYPES.put(id, type);
				return type;
			}
		}
		return null;
	}

	private static void replaceOldestPending(EntityType<?> type) {
		for (Iterator<Pending> it = PENDING.iterator(); it.hasNext();) {
			Pending pending = it.next();
			if (pending.type() == type) {
				pending.projectile().discard();
				it.remove();
				return;
			}
		}
	}
}
