import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Rebuild the vendored library from the inspected SkyCore distribution using ASM 9.10.1. */
public final class ExtractSkyOptimization {
    private static final String ORIGINAL_SHA256 = "81ec1ba4b56a137e5be15ccef877d884241b0c877dd2543607f3001cad118c52";
    private static final List<String> CLASSES = List.of("Optimization", "Module", "Module$ToggleMode", "ModuleCategory",
            "Setting", "ModeSetting", "FloatSetting", "BooleanSetting");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Expected source.jar and destination.jar");
        Path source = Path.of(args[0]), output = Path.of(args[1]).toAbsolutePath();
        if (Files.exists(output) && Files.isSameFile(source, output)) {
            throw new IllegalArgumentException("The destination must differ from the source archive");
        }
        var digest = MessageDigest.getInstance("SHA-256");
        if (!HexFormat.of().formatHex(digest.digest(Files.readAllBytes(source))).equals(ORIGINAL_SHA256)) {
            throw new IOException("The source does not match the inspected SkyCore archive");
        }
        Files.createDirectories(output.getParent());
        Path temp = Files.createTempFile(output.getParent(), "skycore-optimization-", ".tmp");
        try {
            extract(source, temp, digest);
            try {
                Files.move(temp, output, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, output, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void extract(Path source, Path destination, MessageDigest digest) throws IOException {
        try (var jar = new ZipFile(source.toFile()); var out = new ZipOutputStream(Files.newOutputStream(destination))) {
            for (String name : CLASSES) {
                var entry = new ZipEntry("sky/core/" + name + ".class");
                entry.setTimeLocal(java.time.LocalDateTime.of(2000, 1, 1, 0, 0));
                byte[] original;
                try (var input = jar.getInputStream(jar.getEntry(entry.getName()))) {
                    original = input.readAllBytes();
                }
                byte[] ported = switch (name) {
                    case "Module" -> detachClientServices(original);
                    case "ModuleCategory", "FloatSetting" -> updateMinecraftNames(original);
                    default -> original;
                };
                out.putNextEntry(entry);
                out.write(ported);
                out.closeEntry();
                System.out.printf("%-18s %s%n", name, HexFormat.of().formatHex(digest.digest(ported)));
            }
        }
    }

    private static byte[] detachClientServices(byte[] original) {
        var module = new ClassNode();
        new ClassReader(original).accept(module, ClassReader.SKIP_FRAMES);
        if (!module.interfaces.remove("sky/core/vr")) throw new IllegalStateException("Missing original client interface");
        for (MethodNode method : module.methods) {
            switch (method.name) {
                case "setEnabled" -> {
                    // The two guarded sections notify the original HUD and play its toggle sound.
                    // Keep the flag update, enabled guard and both onEnable/onDisable calls.
                    int removed = 0;
                    for (AbstractInsnNode insn : method.instructions.toArray()) {
                        if (insn instanceof FieldInsnNode flag && flag.getOpcode() == Opcodes.GETSTATIC
                                && flag.name.equals("suppressToggleEffects")) {
                            var skip = (JumpInsnNode) flag.getNext();
                            while (insn != skip.label) {
                                var next = insn.getNext();
                                method.instructions.remove(insn);
                                insn = next;
                            }
                            removed++;
                        }
                    }
                    if (removed != 2) throw new IllegalStateException("Unexpected notification guards");
                }
                case "registerEvents", "unregisterEvents" -> {
                    // This module has no event-bus listeners. Its only entry is the render mixin.
                    method.instructions.clear();
                    method.localVariables.clear();
                    method.instructions.add(new InsnNode(Opcodes.RETURN));
                }
            }
        }
        var writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        module.accept(writer);
        return writer.toByteArray();
    }

    private static byte[] updateMinecraftNames(byte[] original) {
        var writer = new ClassWriter(0);
        var remap = new Remapper(Opcodes.ASM9) {
            @Override public String map(String type) {
                return switch (type) {
                    case "net/minecraft/class_3532" -> "net/minecraft/util/Mth";
                    case "net/minecraft/class_2960" -> "net/minecraft/resources/Identifier";
                    default -> type;
                };
            }
            @Override public String mapMethodName(String owner, String name, String descriptor) {
                if (owner.equals("net/minecraft/class_3532") && name.equals("method_15363")) return "clamp";
                if (owner.equals("net/minecraft/class_2960") && name.equals("method_60655")) return "fromNamespaceAndPath";
                return name;
            }
        };
        new ClassReader(original).accept(new ClassRemapper(writer, remap), 0);
        return writer.toByteArray();
    }
}
