package com.example.cheattest.mixin;

import com.example.cheattest.ModuleManager;
import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonNetworkHandler.class)
public class NetworkMixin {
    @Inject(method = "sendPacket", at = @At("HEAD"), cancellable = true)
    private void cheattest$blink(Packet<?> packet, CallbackInfo ci) {
        if (ModuleManager.BLINK != null && ModuleManager.BLINK.enabled
                && !ModuleManager.flushing && packet instanceof PlayerMoveC2SPacket) {
            ModuleManager.BLINK_QUEUE.add(packet);
            ci.cancel();
        }
    }
}
