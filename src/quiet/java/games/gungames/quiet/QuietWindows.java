package games.gungames.quiet;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;

/** Java agent for test clients: their windows stay hidden and never take the keyboard. */
public final class QuietWindows {
    private static final String GLFW = "org/lwjgl/glfw/GLFW";
    private static final int VISIBLE = 0x20004, FOCUSED = 0x20001, FOCUS_ON_SHOW = 0x2000C, COCOA_MENUBAR = 0x51002;

    public static void premain(String args, Instrumentation instrumentation) {
        instrumentation.addTransformer(new ClassFileTransformer() {
            @Override public byte[] transform(ClassLoader loader, String name, Class<?> old, ProtectionDomain domain, byte[] code) { return GLFW.equals(name) ? quiet(code) : null; }
        });
    }

    private static byte[] quiet(byte[] code) {
        ClassReader reader = new ClassReader(code);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String type, String signature, String[] exceptions) {
                MethodVisitor to = super.visitMethod(access, name, type, signature, exceptions);
                return switch (name) {
                    case "glfwInit" -> new MethodVisitor(Opcodes.ASM9, to) {
                        @Override public void visitCode() {
                            super.visitCode();
                            hint(this, "glfwInitHint", COCOA_MENUBAR);
                        }
                    };
                    case "glfwDefaultWindowHints" -> new MethodVisitor(Opcodes.ASM9, to) {
                        @Override public void visitInsn(int opcode) {
                            if (opcode == Opcodes.RETURN) {
                                hint(this, "glfwWindowHint", VISIBLE);
                                hint(this, "glfwWindowHint", FOCUSED);
                                hint(this, "glfwWindowHint", FOCUS_ON_SHOW);
                            }
                            super.visitInsn(opcode);
                        }
                    };
                    case "glfwShowWindow", "glfwFocusWindow", "glfwRequestWindowAttention" -> new MethodVisitor(Opcodes.ASM9, to) {
                        @Override public void visitCode() {
                            super.visitCode();
                            visitInsn(Opcodes.RETURN);
                            visitFrame(Opcodes.F_NEW, 1, new Object[]{Opcodes.LONG}, 0, null);
                        }
                    };
                    default -> to;
                };
            }
        }, ClassReader.EXPAND_FRAMES);
        return writer.toByteArray();
    }

    private static void hint(MethodVisitor to, String method, int hint) {
        to.visitLdcInsn(hint);
        to.visitInsn(Opcodes.ICONST_0);
        to.visitMethodInsn(Opcodes.INVOKESTATIC, GLFW, method, "(II)V", false);
    }
}
