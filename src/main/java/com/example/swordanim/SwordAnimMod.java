package com.example.swordanim;

import dev.kosmx.playerAnim.api.layered.AnimationStack;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.data.IAnimation;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import io.netty.buffer.Unpooled;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.SwordItem;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class SwordAnimMod implements ModInitializer {

    public static final String MOD_ID = "swordanim";
    public static final Identifier COMBO_CHANNEL = new Identifier(MOD_ID, "combo");

    @Override
    public void onInitialize() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient()) return ActionResult.PASS;
            if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
            if (!(player.getStackInHand(hand).getItem() instanceof SwordItem)) {
                return ActionResult.PASS;
            }

            int comboIndex = ComboTracker.next(player.getUuid());

            if (player instanceof ServerPlayerEntity serverPlayer) {
                PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
                buf.writeVarInt(comboIndex);
                ServerPlayNetworking.send(serverPlayer, COMBO_CHANNEL, buf);
            }

            return ActionResult.PASS;
        });
    }

    public static final class ComboTracker {
        private static final Map<UUID, ComboState> STATES = new ConcurrentHashMap<>();
        private static final long RESET_MS = 1200L;

        public static int next(UUID playerId) {
            ComboState state = STATES.computeIfAbsent(playerId, k -> new ComboState());
            long now = System.currentTimeMillis();

            if (now - state.lastAttackTime > RESET_MS) {
                state.index = 0;
            }

            int current = state.index;
            state.index = (state.index + 1) % 3;
            state.lastAttackTime = now;
            return current;
        }

        private static final class ComboState {
            int index = 0;
            long lastAttackTime = 0L;
        }
    }

    public static final class ClientInit implements ClientModInitializer {
        @Override
        public void onInitializeClient() {
            ClientPlayNetworking.registerGlobalReceiver(COMBO_CHANNEL, (client, handler, buf, responseSender) -> {
                int comboIndex = buf.readVarInt();

                client.execute(() -> {
                    ClientPlayerEntity player = client.player;
                    if (player == null) return;

                    String animName = switch (comboIndex) {
                        case 0 -> "slash_1";
                        case 1 -> "slash_2";
                        default -> "slash_3";
                    };

                    Identifier id = new Identifier(MOD_ID, animName);
                    IAnimation animation = PlayerAnimationRegistry.getAnimation(id);
                    if (animation == null) return;

                    AnimationStack stack = PlayerAnimationAccess.getPlayerAnimLayer(player);
                    
                    // 终极防报错写法：
                    ModifierLayer<IAnimation> layer = new ModifierLayer<>();
                    layer.setAnimation(animation);
                    stack.addAnimLayer(layer);
                });
            });
        }
    }
}
    

