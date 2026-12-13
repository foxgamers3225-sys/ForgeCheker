package com.aforja.check;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Impressão digital dos mods, que NÃO depende do nome/id/arquivo do mod.
 * Pega hack renomeado (ex.: Wurst com id e pacote trocados).
 *
 *   C\t<id>\t<Classe1,Classe2,...>   classes com nome típico de hack (KillauraHack, XRayHack...)
 *   R\t<id>\t<h1,h2,...>             SHA-256 (16 hex) das imagens/shaders do mod, os 8 menores
 *
 * O servidor compara o R com a lista "assinaturas.recursos" (hashes do hack original).
 * Renomear pastas e classes não muda o conteúdo das imagens, então o hash continua igual.
 * Só lê os arquivos dos mods que o próprio Fabric carregou.
 */
public final class Fingerprint {

    /** Nome forte: já basta sozinho. */
    private static final Pattern STRONG = Pattern.compile(
            "(?i)^(kill_?aura|x_?ray|nuker|freecam|scaffold(walk)?|auto_?clicker|trigger_?bot|"
            + "crystal_?aura|anchor_?aura|bed_?aura|no_?fall|anti_?knockback|speed_?mine|fast_?break|"
            + "chest_?esp|player_?esp|item_?esp|mob_?esp|tracers)(hack|module|cheat|feature)?$");
    /** Nome fraco: só conta com sufixo de hack (evita pegar classe legítima chamada Reach, Velocity...). */
    private static final Pattern WEAK = Pattern.compile(
            "(?i)^(reach|velocity|esp|jesus|spider|blink|flight|fly|speed|timer|step|glide|"
            + "auto_?totem|auto_?armor|aim_?assist|criticals|search)(hack|module|cheat)$");

    private static final int MAX_CLASSES = 25;
    private static final int MAX_HASHES = 8;
    private static final long MIN_RESOURCE_BYTES = 200; // ignora arquivos minúsculos (iguais em vários mods)

    private Fingerprint() {
    }

    public static String build() {
        List<ModContainer> mods = new ArrayList<>(FabricLoader.getInstance().getAllMods());
        mods.sort(Comparator.comparing(m -> m.getMetadata().getId()));
        StringBuilder sb = new StringBuilder();
        for (ModContainer m : mods) {
            String id = m.getMetadata().getId();
            if (skip(id)) continue;
            TreeSet<String> classes = new TreeSet<>();
            TreeSet<String> hashes = new TreeSet<>();
            try {
                for (Path root : m.getRootPaths()) {
                    try (Stream<Path> s = Files.walk(root)) {
                        s.filter(Files::isRegularFile).forEach(p -> scan(p, classes, hashes));
                    }
                }
            } catch (Throwable ignored) {
            }
            if (!classes.isEmpty()) {
                sb.append("C\t").append(clean(id)).append('\t')
                  .append(String.join(",", classes.stream().limit(MAX_CLASSES).toList())).append('\n');
            }
            if (!hashes.isEmpty()) {
                sb.append("R\t").append(clean(id)).append('\t')
                  .append(String.join(",", hashes.stream().limit(MAX_HASHES).toList())).append('\n');
            }
        }
        return sb.toString();
    }

    private static void scan(Path p, TreeSet<String> classes, TreeSet<String> hashes) {
        String name = p.getFileName().toString();
        try {
            if (name.endsWith(".class")) {
                if (name.indexOf('$') >= 0) return;
                String simple = name.substring(0, name.length() - 6);
                if (STRONG.matcher(simple).matches() || WEAK.matcher(simple).matches()) classes.add(simple);
            } else if (name.endsWith(".png") || name.endsWith(".fsh") || name.endsWith(".vsh") || name.endsWith(".glsl")) {
                if (Files.size(p) < MIN_RESOURCE_BYTES) return;
                byte[] d = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p));
                hashes.add(HexFormat.of().formatHex(d).substring(0, 16));
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean skip(String id) {
        return id.equals("java") || id.equals("minecraft") || id.equals("fabricloader")
                || id.equals("forjacheck") || id.equals("mixinextras") || id.startsWith("fabric-") || id.equals("fabric");
    }

    private static String clean(String s) {
        return s == null ? "-" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }
}
