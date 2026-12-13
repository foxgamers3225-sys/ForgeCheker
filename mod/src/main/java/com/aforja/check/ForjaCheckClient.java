package com.aforja.check;

import io.netty.buffer.ByteBuf;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;

/**
 * ForjaCheck (cliente): ao entrar no servidor, manda a lista de mods carregados no Minecraft
 * (id, versão, nome, sha1 do .jar, nome do arquivo) e os resource packs ativos.
 * Só lê o que o próprio Fabric carregou; não olha nenhuma outra pasta do PC.
 */
public final class ForjaCheckClient implements ClientModInitializer {

    /** Cliente -> servidor: a lista. */
    public record ModListPayload(String data) implements CustomPayload {
        public static final CustomPayload.Id<ModListPayload> ID =
                new CustomPayload.Id<>(Identifier.of("forjacheck", "mods"));
        public static final PacketCodec<ByteBuf, ModListPayload> CODEC =
                PacketCodecs.string(32000).xmap(ModListPayload::new, ModListPayload::data);

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Servidor -> cliente: "manda de novo". */
    public record RequestPayload() implements CustomPayload {
        public static final RequestPayload INSTANCE = new RequestPayload();
        public static final CustomPayload.Id<RequestPayload> ID =
                new CustomPayload.Id<>(Identifier.of("forjacheck", "pedir"));
        public static final PacketCodec<ByteBuf, RequestPayload> CODEC = PacketCodec.unit(INSTANCE);

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Servidor -> cliente: desafio de integridade (número aleatório em hex). */
    public record ChallengePayload(String nonce) implements CustomPayload {
        public static final CustomPayload.Id<ChallengePayload> ID =
                new CustomPayload.Id<>(Identifier.of("forjacheck", "desafio"));
        public static final PacketCodec<ByteBuf, ChallengePayload> CODEC =
                PacketCodecs.string(256).xmap(ChallengePayload::new, ChallengePayload::nonce);

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Cliente -> servidor: SHA-256(número + bytes do próprio jar do ForjaCheck). */
    public record ChallengeReply(String answer) implements CustomPayload {
        public static final CustomPayload.Id<ChallengeReply> ID =
                new CustomPayload.Id<>(Identifier.of("forjacheck", "resposta"));
        public static final PacketCodec<ByteBuf, ChallengeReply> CODEC =
                PacketCodecs.string(256).xmap(ChallengeReply::new, ChallengeReply::answer);

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Cliente -> servidor: mods que mandaram pacotes sensíveis sozinhos (a cada 5 s). */
    public record AlertPayload(String data) implements CustomPayload {
        public static final CustomPayload.Id<AlertPayload> ID =
                new CustomPayload.Id<>(Identifier.of("forjacheck", "alerta"));
        public static final PacketCodec<ByteBuf, AlertPayload> CODEC =
                PacketCodecs.string(8000).xmap(AlertPayload::new, AlertPayload::data);

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    private static final int MAX_BYTES = 30000;
    private String targetLines;
    private int ticks;
    private String modLines = "";
    private String fpLines = "";
    private byte[] selfJar;

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.playC2S().register(ModListPayload.ID, ModListPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RequestPayload.ID, RequestPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ChallengePayload.ID, ChallengePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ChallengeReply.ID, ChallengeReply.CODEC);
        PayloadTypeRegistry.playC2S().register(AlertPayload.ID, AlertPayload.CODEC);

        modLines = buildModLines();
        fpLines = Fingerprint.build();
        selfJar = readSelfJar();

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> sendList());
        ClientPlayNetworking.registerGlobalReceiver(RequestPayload.ID, (payload, context) -> sendList());
        ClientPlayNetworking.registerGlobalReceiver(ChallengePayload.ID, (payload, context) -> answer(payload.nonce()));

        // Botão quadrado "⚒" ao lado do Multijogador na tela inicial: abre a explicação do mod.
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof TitleScreen)) return;
            int x = 4, y = 4; // reserva, se não achar o botão Multijogador
            for (ClickableWidget b : Screens.getButtons(screen)) {
                if (b.getMessage().getContent() instanceof TranslatableTextContent t && t.getKey().equals("menu.multiplayer")) {
                    x = b.getX() + b.getWidth() + 4;
                    y = b.getY();
                    break;
                }
            }
            Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("§6⚒"),
                            b -> client.setScreen(new InfoScreen(screen)))
                    .dimensions(x, y, 20, 20)
                    .tooltip(Tooltip.of(Text.literal("§6ForjaCheck§f: o que este mod faz")))
                    .build());
        });

        // A cada 5 s manda o resumo de comportamento (só se algum mod mandou pacote sensível sozinho).
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (++ticks < 100) return;
            ticks = 0;
            String data = BehaviorMonitor.drain();
            if (data == null || client.getNetworkHandler() == null) return;
            if (data.length() > 7900) data = data.substring(0, data.lastIndexOf('\n', 7900) + 1);
            try {
                ClientPlayNetworking.send(new AlertPayload(data));
            } catch (Exception ignored) {
            }
        });
    }

    /** Responde o desafio: SHA-256 do número (texto) seguido dos bytes do jar do ForjaCheck. */
    private void answer(String nonce) {
        String out = "-";
        if (selfJar != null && nonce.length() <= 128) {
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                md.update(nonce.getBytes(StandardCharsets.UTF_8));
                md.update(selfJar);
                out = HexFormat.of().formatHex(md.digest());
            } catch (Exception ignored) {
            }
        }
        ClientPlayNetworking.send(new ChallengeReply(nonce + ":" + out));
    }

    /** Lê o próprio arquivo .jar do ForjaCheck (o mesmo que o jogador colocou na pasta mods). */
    private static byte[] readSelfJar() {
        try {
            ModOrigin origin = FabricLoader.getInstance().getModContainer("forjacheck").orElseThrow().getOrigin();
            if (origin.getKind() != ModOrigin.Kind.PATH || origin.getPaths().isEmpty()) return null;
            Path p = origin.getPaths().get(0);
            if (!Files.isRegularFile(p)) return null; // rodando pelo ambiente de desenvolvimento
            return Files.readAllBytes(p);
        } catch (Exception e) {
            return null;
        }
    }

    private void sendList() {
        StringBuilder sb = new StringBuilder();
        String loader = FabricLoader.getInstance().getModContainer("fabricloader")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
        String self = FabricLoader.getInstance().getModContainer("forjacheck")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
        sb.append("V\t1\t").append(loader).append('\t').append(self).append('\n');
        sb.append(modLines);
        if (targetLines == null) targetLines = BehaviorMonitor.mixinTargetsReport();
        sb.append(targetLines);
        // resource packs ativos (pegam packs de X-ray, por exemplo)
        try {
            for (String id : MinecraftClient.getInstance().getResourcePackManager().getEnabledIds()) {
                sb.append("P\t").append(clean(id)).append('\n');
            }
        } catch (Exception ignored) {
        }
        // impressão digital dos mods (classes e imagens), pega hack renomeado
        sb.append(fpLines);
        String data = sb.toString();
        byte[] bytes = data.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) {
            // corta numa quebra de linha para caber no pacote
            String cut = new String(bytes, 0, MAX_BYTES, StandardCharsets.UTF_8);
            data = cut.substring(0, Math.max(0, cut.lastIndexOf('\n') + 1)) + "X\tcortado\n";
        }
        ClientPlayNetworking.send(new ModListPayload(data));
    }

    private static String buildModLines() {
        List<ModContainer> mods = new ArrayList<>(FabricLoader.getInstance().getAllMods());
        mods.sort(Comparator.comparing(m -> m.getMetadata().getId()));
        StringBuilder sb = new StringBuilder();
        for (ModContainer m : mods) {
            String id = m.getMetadata().getId();
            if (id.equals("java") || id.equals("minecraft")) continue;
            String sha = "-";
            String file = "-";
            boolean nested = false;
            try {
                ModOrigin origin = m.getOrigin();
                if (origin.getKind() == ModOrigin.Kind.PATH && !origin.getPaths().isEmpty()) {
                    Path p = origin.getPaths().get(0);
                    file = p.getFileName().toString();
                    if (Files.isRegularFile(p)) sha = sha1(p);
                } else if (origin.getKind() == ModOrigin.Kind.NESTED) {
                    nested = true;
                }
            } catch (Exception ignored) {
            }
            sb.append(nested ? "N" : "M").append('\t')
              .append(clean(id)).append('\t')
              .append(clean(m.getMetadata().getVersion().getFriendlyString())).append('\t')
              .append(clean(m.getMetadata().getName())).append('\t')
              .append(sha).append('\t')
              .append(clean(file)).append('\n');
        }
        return sb.toString();
    }

    private static String clean(String s) {
        return s == null ? "-" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }

    private static String sha1(Path p) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-1");
        try (InputStream in = Files.newInputStream(p)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        return HexFormat.of().formatHex(md.digest());
    }
}
