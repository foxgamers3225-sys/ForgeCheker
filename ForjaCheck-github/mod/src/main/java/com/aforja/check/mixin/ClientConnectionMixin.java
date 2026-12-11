package com.aforja.check.mixin;

import com.aforja.check.BehaviorMonitor;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vê cada pacote que o jogo manda ao servidor, para descobrir QUEM pediu o envio. */
@Mixin(ClientConnection.class)
public abstract class ClientConnectionMixin {

    @Inject(method = "send(Lnet/minecraft/network/packet/Packet;)V", at = @At("HEAD"), require = 0)
    private void forjacheck$onSend(Packet<?> packet, CallbackInfo ci) {
        BehaviorMonitor.onSend(packet);
    }
}
