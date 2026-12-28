package dev.voicemusic;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MergeClientSoundEvent;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public class VoiceMusic implements ClientModInitializer, VoicechatPlugin {
    public static volatile boolean useRealMic = false;
    private static volatile float volume = 0.5F;
    private static final SpotifyCapture capture = new SpotifyCapture();

    @Override
    public String getPluginId() {
        return "voicemusic";
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MergeClientSoundEvent.class, event -> {
            short[] frame = capture.poll();
            if (frame == null) return;
            for (int i = 0; i < frame.length; i++) frame[i] = (short) (frame[i] * volume);
            event.mergeAudio(frame);
        });
    }

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(literal("music")
                .then(literal("on").executes(c -> {
                    capture.start(message -> say(c.getSource(), message));
                    return 1;
                }))
                .then(literal("off").executes(c -> {
                    capture.stop();
                    return say(c.getSource(), "Music off");
                }))
                .then(literal("volume").then(argument("percent", IntegerArgumentType.integer(0, 100)).executes(c -> {
                    int percent = IntegerArgumentType.getInteger(c, "percent");
                    volume = percent / 100F;
                    return say(c.getSource(), "Music volume " + percent + "%");
                })))
                .then(literal("realmic").executes(c -> {
                    useRealMic = !useRealMic;
                    return say(c.getSource(), (useRealMic ? "Real mic on" : "Fake mic on") + ". Rejoin the server to apply.");
                }))));
    }

    private static int say(FabricClientCommandSource source, String message) {
        source.getClient().execute(() -> source.sendFeedback(Component.literal("[Music] " + message)));
        return 1;
    }
}
