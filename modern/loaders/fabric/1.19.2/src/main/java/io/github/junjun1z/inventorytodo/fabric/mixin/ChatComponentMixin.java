package io.github.junjun1z.inventorytodo.fabric.mixin;

import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.junjun1z.inventorytodo.share.ShareClient;

/** Hides the whisper lines of a sent ToDo list (this Fabric API has no client chat event). */
@Mixin(ChatComponent.class)
public class ChatComponentMixin {

    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V", at = @At("HEAD"), cancellable = true)
    private void inventorytodo$addMessage(Component message, MessageSignature signature, GuiMessageTag tag, CallbackInfo ci) {
        if (ShareClient.INSTANCE.onChat(message.getString(), null)) ci.cancel();
    }
}
