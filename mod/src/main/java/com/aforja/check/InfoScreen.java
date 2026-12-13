package com.aforja.check;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConfirmLinkScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Tela que explica para que o ForjaCheck serve. Abre pelo botão "ForjaCheck" na tela inicial. */
public final class InfoScreen extends Screen {

    public static final String GITHUB = "https://github.com/foxgamers3225-sys/ForgeCheker";

    /** Escudo da Forja em pixel art (16x16, ARGB; 0 = transparente). */
    private static final int[][] ART = {
            {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0},
            {0, 0, 0xFF140C0A, 0xFF140C0A, 0xFF140C0A, 0xFF140C0A, 0xFF140C0A, 0xFF140C0A, 0xFF140C0A, 0xFF140C0A, 0xFF140C0A, 0xFF140C0A, 0xFF140C0A, 0xFF140C0A, 0, 0},
            {0, 0xFF140C0A, 0xFFAAAAB2, 0xFFAAAAB2, 0xFFAAAAB2, 0xFFAAAAB2, 0xFFAAAAB2, 0xFFAAAAB2, 0xFFAAAAB2, 0xFFAAAAB2, 0xFFAAAAB2, 0xFFAAAAB2, 0xFFAAAAB2, 0xFFAAAAB2, 0xFF140C0A, 0},
            {0, 0xFF140C0A, 0xFFAAAAB2, 0xFFE2603A, 0xFFE2603A, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFAAAAB2, 0xFF140C0A, 0},
            {0, 0xFF140C0A, 0xFFAAAAB2, 0xFFE2603A, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFFFC85A, 0xFFB23022, 0xFFAAAAB2, 0xFF140C0A, 0},
            {0, 0xFF140C0A, 0xFFAAAAB2, 0xFFB23022, 0xFFB23022, 0xFF28282E, 0xFF28282E, 0xFF28282E, 0xFF28282E, 0xFF28282E, 0xFF28282E, 0xFFB23022, 0xFFFF963C, 0xFFAAAAB2, 0xFF140C0A, 0},
            {0, 0xFF140C0A, 0xFFAAAAB2, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFF28282E, 0xFF28282E, 0xFF28282E, 0xFF28282E, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFAAAAB2, 0xFF140C0A, 0},
            {0, 0xFF140C0A, 0xFFAAAAB2, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFF28282E, 0xFF28282E, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFAAAAB2, 0xFF140C0A, 0},
            {0, 0xFF140C0A, 0xFFAAAAB2, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFF28282E, 0xFF28282E, 0xFF28282E, 0xFF28282E, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFAAAAB2, 0xFF140C0A, 0},
            {0, 0, 0xFF140C0A, 0xFFAAAAB2, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFFFC85A, 0xFFB23022, 0xFFAAAAB2, 0xFF140C0A, 0, 0},
            {0, 0, 0xFF140C0A, 0xFFAAAAB2, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFAAAAB2, 0xFF140C0A, 0, 0},
            {0, 0, 0, 0xFF140C0A, 0xFFAAAAB2, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFAAAAB2, 0xFF140C0A, 0, 0, 0},
            {0, 0, 0, 0, 0xFF140C0A, 0xFFAAAAB2, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFB23022, 0xFFAAAAB2, 0xFF140C0A, 0, 0, 0, 0},
            {0, 0, 0, 0, 0, 0xFF140C0A, 0xFFAAAAB2, 0xFFB23022, 0xFFB23022, 0xFFAAAAB2, 0xFF140C0A, 0, 0, 0, 0, 0},
            {0, 0, 0, 0, 0, 0, 0xFF140C0A, 0xFFAAAAB2, 0xFFAAAAB2, 0xFF140C0A, 0, 0, 0, 0, 0, 0},
            {0, 0, 0, 0, 0, 0, 0, 0xFF140C0A, 0xFF140C0A, 0, 0, 0, 0, 0, 0, 0}
    };

    private static final String[] LINES = {
            "§6§lPara que serve",
            "§fÉ o mod obrigatório da A Forja. Ele ajuda o anticheat a manter o jogo justo para todo mundo.",
            "",
            "§a§lO que ele envia ao servidor",
            "§f• A lista de mods e resource packs ativos no seu Minecraft",
            "§f• Quais mods mandam ataque, movimento ou inventário sozinhos (sem ser você)",
            "§f• Uma prova de que este arquivo é o oficial, sem alterações",
            "",
            "§c§lO que ele NÃO faz",
            "§f• Não lê arquivos, fotos, senhas ou outras pastas do seu PC",
            "§f• Não envia nada para nenhum lugar além do servidor em que você está",
            "§f• Não muda o jogo e não pesa no FPS",
            "",
            "§7O código é aberto: qualquer um pode conferir no GitHub.",
    };

    private final Screen parent;
    private final List<OrderedText> wrapped = new ArrayList<>();

    public InfoScreen(Screen parent) {
        super(Text.literal("ForjaCheck"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int textWidth = Math.min(340, this.width - 40);
        wrapped.clear();
        for (String line : LINES) {
            if (line.isEmpty()) {
                wrapped.add(OrderedText.EMPTY);
            } else {
                wrapped.addAll(this.textRenderer.wrapLines(Text.literal(line), textWidth));
            }
        }
        int bw = 120;
        int by = this.height - 28;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Ver o código (GitHub)"),
                b -> ConfirmLinkScreen.open(this, GITHUB)).dimensions(this.width / 2 - bw - 4, by, bw, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Fechar"),
                b -> this.close()).dimensions(this.width / 2 + 4, by, bw, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        // imagem: escudo da Forja, 4x de tamanho (64x64)
        int scale = this.height < 300 ? 3 : 4;
        int size = 16 * scale;
        int ax = this.width / 2 - size / 2;
        int ay = 8;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int c = ART[y][x];
                if (c != 0) {
                    context.fill(ax + x * scale, ay + y * scale, ax + (x + 1) * scale, ay + (y + 1) * scale, c);
                }
            }
        }

        int y = ay + size + 6;
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal("§6§lForjaCheck §7v" + version()), this.width / 2, y, 0xFFFFFFFF);
        y += 16;

        int textWidth = Math.min(340, this.width - 40);
        int x0 = this.width / 2 - textWidth / 2;
        int bottom = this.height - 34;
        for (OrderedText line : wrapped) {
            if (y + 9 > bottom) break;
            context.drawTextWithShadow(this.textRenderer, line, x0, y, 0xFFFFFFFF);
            y += 10;
        }
    }

    @Override
    public void close() {
        if (this.client != null) this.client.setScreen(parent);
    }

    private static String version() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("forjacheck")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }
}
