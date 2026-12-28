package dev.voicemusic.mixin;

import dev.voicemusic.SilentMic;
import dev.voicemusic.VoiceMusic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives Simple Voice Chat a silent fake mic, so no real one is needed. */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.voice.client.microphone.MicrophoneManager", remap = false)
public class MicrophoneManagerMixin {
    @Inject(method = "createMicrophone", at = @At("HEAD"), cancellable = true, remap = false)
    private static void voicemusic$fakeMic(CallbackInfoReturnable<Object> cir) {
        if (!VoiceMusic.useRealMic) {
            cir.setReturnValue(SilentMic.create());
        }
    }
}
