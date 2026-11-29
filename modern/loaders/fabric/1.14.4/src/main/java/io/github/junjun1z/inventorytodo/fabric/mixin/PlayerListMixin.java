package io.github.junjun1z.inventorytodo.fabric.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.github.junjun1z.inventorytodo.share.ShareServer;

/** Shared lists: a player left (their item counts are dropped). */
@Mixin(PlayerList.class)
public class PlayerListMixin {

    @Inject(method = "remove", at = @At("HEAD"))
    private void inventorytodo$remove(ServerPlayer player, CallbackInfo ci) {
        ShareServer s = ShareServer.INSTANCE;
        if (s != null) s.onLogout(player.getUUID());
    }
}
