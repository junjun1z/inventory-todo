package io.github.junjun1z.inventorytodo.fabric.mixin;

import net.minecraft.client.player.LocalPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.junjun1z.inventorytodo.share.Commands;

/** /invtodo and /itodo run on the client (typed or clicked in chat); they are never sent to the server. */
@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {

    @Inject(method = "chat", at = @At("HEAD"), cancellable = true)
    private void inventorytodo$chat(String message, CallbackInfo ci) {
        if (message != null && message.startsWith("/") && Commands.intercept(message, true)) ci.cancel();
    }
}
