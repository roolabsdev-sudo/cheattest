package com.example.cheattest.mixin;

import com.example.cheattest.Module;
import com.example.cheattest.ModuleManager;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientPlayerEntity.class)
public class NoSlowMixin {
    // require = 0: if this target isn't found on your exact version the mod still loads (NoSlow just won't work).
    @Redirect(method = "tickMovement",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z"),
            require = 0)
    private boolean cheattest$noSlow(ClientPlayerEntity self) {
        for (Module m : ModuleManager.MODULES) {
            if (m.name.equals("NoSlow") && m.enabled) return false;
        }
        return self.isUsingItem();
    }
}
