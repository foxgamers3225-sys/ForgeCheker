package com.aforja.check;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.block.AbstractBlock;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.transformer.Config;

import java.lang.reflect.Method;
import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Descobre QUAL mod pediu o envio de pacotes sensíveis (ataque, movimento, mineração,
 * inventário, interação). Se foi o próprio Minecraft (o jogador clicou), nada acontece.
 * Se foi outro mod (ex.: KillAura atacando sozinho), conta e avisa o servidor a cada 5 s.
 *
 * Também lista, para cada mod, quais partes do jogo ele modifica (alvos de mixin).
 */
public final class BehaviorMonitor {

    private BehaviorMonitor() {}

    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private static final Map<String, AtomicInteger> counts = new ConcurrentHashMap<>();
    private static volatile Map<String, String> pathToMod;      // jar -> mod id
    private static volatile TreeMap<String, String> mixinPkgToMod; // pacote de mixin -> mod id
    private static final ThreadLocal<Boolean> busy = ThreadLocal.withInitial(() -> false);

    private static final ClassValue<String> CLASS_MOD = new ClassValue<>() {
        @Override
        protected String computeValue(Class<?> type) {
            return modOfCodeSource(type);
        }
    };

    // ---------------- pacotes ----------------

    private static String category(Packet<?> p) {
        if (p instanceof PlayerInteractEntityC2SPacket) return "ataque";
        if (p instanceof HandSwingC2SPacket) return "ataque";
        if (p instanceof PlayerMoveC2SPacket) return "movimento";
        if (p instanceof PlayerActionC2SPacket) return "mineracao";
        if (p instanceof ClickSlotC2SPacket) return "inventario";
        if (p instanceof PlayerInteractBlockC2SPacket) return "interacao";
        return null;
    }

    /** Chamado pelo mixin a cada pacote enviado. Nunca pode quebrar o jogo. */
    public static void onSend(Packet<?> packet) {
        if (busy.get()) return;
        String cat;
        try {
            cat = category(packet);
        } catch (Throwable t) {
            return;
        }
        if (cat == null) return;
        busy.set(true);
        try {
            String mod = WALKER.walk(frames -> frames.limit(64)
                    .map(BehaviorMonitor::modOfFrame)
                    .filter(m -> m != null && !ignored(m))
                    .findFirst().orElse(null));
            if (mod != null) counts.computeIfAbsent(mod + "\t" + cat, k -> new AtomicInteger()).incrementAndGet();
        } catch (Throwable ignored) {
        } finally {
            busy.set(false);
        }
    }

    /** Devolve as linhas "A\tmod\tcategoria\tquantidade" e zera a contagem. */
    public static String drain() {
        if (counts.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (String key : new ArrayList<>(counts.keySet())) {
            AtomicInteger c = counts.remove(key);
            if (c != null && c.get() > 0) sb.append("A\t").append(key).append('\t').append(c.get()).append('\n');
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    // ---------------- de quem é cada pedaço de código ----------------

    private static boolean ignored(String mod) {
        return mod.equals("minecraft") || mod.equals("java") || mod.equals("fabricloader")
                || mod.equals("forjacheck") || mod.equals("mixinextras")
                || mod.equals("fabric-api") || mod.startsWith("fabric-") || mod.equals("fabric");
    }

    private static String modOfFrame(StackWalker.StackFrame f) {
        Class<?> k = f.getDeclaringClass();
        String name = f.getMethodName();
        // Código de outro mod "colado" dentro de uma classe do Minecraft por mixin.
        if (name.indexOf('$') >= 0) {
            String viaMixin = modOfMergedMethod(k, name, f);
            if (viaMixin != null) return viaMixin;
        }
        return CLASS_MOD.get(k);
    }

    private static final Map<String, String> mergedCache = new ConcurrentHashMap<>();

    private static String modOfMergedMethod(Class<?> k, String name, StackWalker.StackFrame f) {
        String key = k.getName() + "#" + name + f.getDescriptor();
        String cached = mergedCache.get(key);
        if (cached != null) return cached.isEmpty() ? null : cached;
        String result = null;
        try {
            Method m = k.getDeclaredMethod(name, f.getMethodType().parameterArray());
            for (var a : m.getDeclaredAnnotations()) {
                if (a.annotationType().getName().equals("org.spongepowered.asm.mixin.transformer.meta.MixinMerged")) {
                    String mixinClass = (String) a.annotationType().getMethod("mixin").invoke(a);
                    result = modOfMixinClass(mixinClass);
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
        mergedCache.put(key, result == null ? "" : result);
        return result;
    }

    private static String modOfMixinClass(String mixinClass) {
        TreeMap<String, String> map = mixinPackages();
        String best = null;
        for (Map.Entry<String, String> e : map.entrySet()) {
            if (mixinClass.startsWith(e.getKey()) && (best == null || e.getKey().length() > best.length())) best = e.getKey();
        }
        return best == null ? null : map.get(best);
    }

    private static TreeMap<String, String> mixinPackages() {
        TreeMap<String, String> m = mixinPkgToMod;
        if (m != null) return m;
        m = new TreeMap<>();
        try {
            for (Config c : Mixins.getConfigs()) {
                IMixinConfig cfg = c.getConfig();
                Object mod = cfg.getDecoration("fabric-modId");
                String pkg = cfg.getMixinPackage();
                if (mod != null && pkg != null && !pkg.isEmpty()) m.put(pkg, mod.toString());
            }
        } catch (Throwable ignored) {
        }
        mixinPkgToMod = m;
        return m;
    }

    private static String modOfCodeSource(Class<?> k) {
        try {
            CodeSource cs = k.getProtectionDomain().getCodeSource();
            if (cs == null) return null;
            URL url = cs.getLocation();
            if (url == null) return null;
            String key = normalize(Paths.get(url.toURI()));
            return paths().get(key);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Map<String, String> paths() {
        Map<String, String> m = pathToMod;
        if (m != null) return m;
        m = new HashMap<>();
        for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
            try {
                ModOrigin o = c.getOrigin();
                if (o.getKind() == ModOrigin.Kind.PATH) {
                    for (Path p : o.getPaths()) m.put(normalize(p), c.getMetadata().getId());
                }
            } catch (Throwable ignored) {
            }
        }
        pathToMod = m;
        return m;
    }

    private static String normalize(Path p) {
        try {
            return p.toAbsolutePath().normalize().toString().toLowerCase(Locale.ROOT);
        } catch (Throwable t) {
            return p.toString().toLowerCase(Locale.ROOT);
        }
    }

    // ---------------- o que cada mod modifica ----------------

    /** Linhas "T\tmod\tcategorias" com as partes sensíveis do jogo que cada mod altera por mixin. */
    public static String mixinTargetsReport() {
        Map<String, String> sensitive = new HashMap<>();
        try {
            put(sensitive, ClientPlayerInteractionManager.class, "combate");
            put(sensitive, ClientPlayerEntity.class, "movimento");
            put(sensitive, KeyboardInput.class, "movimento");
            put(sensitive, ClientConnection.class, "rede");
            put(sensitive, ClientPlayNetworkHandler.class, "rede");
            put(sensitive, GameRenderer.class, "mira-alcance");
            put(sensitive, AbstractBlock.class, "blocos-xray");
            put(sensitive, AbstractBlock.AbstractBlockState.class, "blocos-xray");
        } catch (Throwable ignored) {
        }
        Map<String, Set<String>> byMod = new TreeMap<>();
        try {
            for (Config c : Mixins.getConfigs()) {
                IMixinConfig cfg = c.getConfig();
                Object mod = cfg.getDecoration("fabric-modId");
                if (mod == null || ignored(mod.toString())) continue;
                for (String t : cfg.getTargets()) {
                    String cat = sensitive.get(t.replace('/', '.'));
                    if (cat != null) byMod.computeIfAbsent(mod.toString(), k -> new TreeSet<>()).add(cat);
                }
            }
        } catch (Throwable ignored) {
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Set<String>> e : byMod.entrySet()) {
            sb.append("T\t").append(e.getKey()).append('\t').append(String.join(",", e.getValue())).append('\n');
        }
        return sb.toString();
    }

    private static void put(Map<String, String> m, Class<?> k, String cat) {
        m.put(k.getName(), cat);
    }
}
