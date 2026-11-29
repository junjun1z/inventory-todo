package io.github.junjun1z.inventorytodo.fabric.mixin;


import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.junjun1z.inventorytodo.share.ShareClient;

/** Hides the whisper lines of a sent ToDo list (no chat event in this Fabric API version). */
@Mixin(Gui.class)
public class GuiChatMixin {

    @Inject(method = "handleChat", at = @At("HEAD"), cancellable = true)
    private void inventorytodo$handleChat(ChatType type, Component message, CallbackInfo ci) {
        if (type == ChatType.GAME_INFO) return;
        if (ShareClient.INSTANCE.onChat(message.getString(), null)) ci.cancel();
    }
}
