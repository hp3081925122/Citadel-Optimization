package com.hp.citadelopt.mixin;

import java.util.List;
import java.util.Set;
import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Mixin 配置插件：
 * 1. 检测外部优化模组（如 alexscavesopt），自动让位重叠的地表规则 Mixin；
 * 2. 在 postApply 阶段安全移除 Citadel 两个空体 @SubscribeEvent 监听器的注解；
 * 3. 在 postApply 阶段为 Citadel 注入到原版类的高频 void 事件处理器添加零分配监听器守卫。
 */
public final class CitadelOptMixinPlugin implements IMixinConfigPlugin {
    private static final String SUBSCRIBE_EVENT_DESC = "Lnet/minecraftforge/eventbus/api/SubscribeEvent;";
    private boolean hasAlexsCavesOpt;

    @Override
    public void onLoad(String mixinPackage) {
        LoadingModList modList = LoadingModList.get();
        this.hasAlexsCavesOpt = modList != null && modList.getModFileById("alexscavesopt") != null;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        // 已安装 Alex's Caves Optimization 时，地表规则跳过优化交由其更完整的管线处理，避免重复包装
        if (this.hasAlexsCavesOpt && (mixinClassName.endsWith(".CitadelSurfaceRuleWrapperMixin")
                || mixinClassName.endsWith(".SurfaceSystemMixin")
                || mixinClassName.endsWith(".BiomeConditionSourceAccessor")
                || mixinClassName.endsWith(".SurfaceRulesContextAccessor")
                || mixinClassName.endsWith(".BiomeManagerAccessor"))) {
            return false;
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (mixinClassName.endsWith(".AbstractPathJobMixin")) {
            optimizeVisitedNodes(targetClass);
        } else if (mixinClassName.endsWith(".CitadelEventsMixin")) {
            stripEmptySubscribeEvent(targetClass, "onEntityUpdateDebug");
        } else if (mixinClassName.endsWith(".ClientProxyMixin")) {
            stripEmptySubscribeEvent(targetClass, "postRenderStage");
        } else if (mixinClassName.endsWith(".ChunkGeneratorEventGuardMixin")) {
            guardInjectedVoidHandler(targetClass, "$citadel_getMobsAt",
                    "com/hp/citadelopt/event/CitadelEventGuards", "hasMergeStructureSpawnsListeners");
        } else if (mixinClassName.endsWith(".LivingEntityRendererEventGuardMixin")) {
            guardInjectedVoidHandler(targetClass, "$citadel_render_setupAnim_before",
                    "com/hp/citadelopt/client/ClientEventGuards", "hasPreSetupAnimationsListeners");
            guardInjectedVoidHandler(targetClass, "$citadel_render_setupAnim_after",
                    "com/hp/citadelopt/client/ClientEventGuards", "hasPostSetupAnimationsListeners");
            guardInjectedVoidHandler(targetClass, "$citadel_render_renderToBuffer",
                    "com/hp/citadelopt/client/ClientEventGuards", "hasPostRenderModelListeners");
            guardInjectedVoidHandler(targetClass, "$citadel_setupRotations",
                    "com/hp/citadelopt/client/ClientEventGuards", "hasSetupRotationsListeners");
        }
    }

    // 只改写本类读取 nodesVisited 后紧接的整数键访问。其他模组改变指令形态时保留原调用。
    private static void optimizeVisitedNodes(ClassNode target) {
        for (MethodNode method : target.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof FieldInsnNode field) || field.getOpcode() != Opcodes.GETFIELD
                        || !target.name.equals(field.owner) || !"nodesVisited".equals(field.name)
                        || !"Ljava/util/Map;".equals(field.desc)) {
                    continue;
                }
                AbstractInsnNode key = field.getNext();
                if (key instanceof VarInsnNode local && local.getOpcode() == Opcodes.ILOAD) {
                    key = key.getNext();
                } else if (key instanceof VarInsnNode self && self.getOpcode() == Opcodes.ALOAD && self.var == 0
                        && self.getNext() instanceof FieldInsnNode start && start.getOpcode() == Opcodes.GETFIELD
                        && target.name.equals(start.owner) && "start".equals(start.name)
                        && start.getNext() instanceof MethodInsnNode compute && compute.getOpcode() == Opcodes.INVOKESTATIC
                        && target.name.equals(compute.owner) && "computeNodeKey".equals(compute.name)
                        && compute.desc.equals("(" + start.desc + ")I")) {
                    key = compute.getNext();
                } else {
                    continue;
                }
                if (!(key instanceof MethodInsnNode box) || box.getOpcode() != Opcodes.INVOKESTATIC
                        || !"java/lang/Integer".equals(box.owner) || !"valueOf".equals(box.name)
                        || !"(I)Ljava/lang/Integer;".equals(box.desc)) {
                    continue;
                }
                AbstractInsnNode op = box.getNext();
                boolean put = op instanceof VarInsnNode && op.getOpcode() == Opcodes.ALOAD;
                if (put) {
                    op = op.getNext();
                }
                if (!(op instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKEINTERFACE
                        || !"java/util/Map".equals(call.owner)
                        || !(put ? "put" : "get").equals(call.name)
                        || !(put ? "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
                                 : "(Ljava/lang/Object;)Ljava/lang/Object;").equals(call.desc)) {
                    continue;
                }
                method.instructions.remove(box);
                method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC,
                        "com/hp/citadelopt/pathfinding/PathfindingOpt", put ? "putVisited" : "getVisited",
                        put ? "(Ljava/util/Map;ILjava/lang/Object;)Ljava/lang/Object;"
                            : "(Ljava/util/Map;I)Ljava/lang/Object;", false));
            }
        }
    }

    /** 仅当目标方法体确实为空（只有 RETURN 指令）时才移除 @SubscribeEvent 注解，绝对不改变任何有效逻辑。 */
    private static void stripEmptySubscribeEvent(ClassNode classNode, String methodName) {
        for (MethodNode method : classNode.methods) {
            if (!method.name.equals(methodName) || method.visibleAnnotations == null) {
                continue;
            }
            if (!isBodyEmptyVoid(method)) {
                continue;
            }
            method.visibleAnnotations.removeIf((AnnotationNode a) -> SUBSCRIBE_EVENT_DESC.equals(a.desc));
        }
    }

    private static boolean isBodyEmptyVoid(MethodNode method) {
        if (!method.desc.endsWith(")V")) {
            return false;
        }
        int realOps = 0;
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            int op = insn.getOpcode();
            if (op < 0) {
                continue;
            }
            if (op == Opcodes.RETURN) {
                realOps++;
            } else {
                return false;
            }
        }
        return realOps == 1;
    }

    /** 为 Citadel 注入到原版类中的 void 处理器前置零分配监听器检查；若方法不存在则安全跳过。 */
    private static void guardInjectedVoidHandler(ClassNode classNode, String suffix, String guardOwner, String guardMethod) {
        for (MethodNode method : classNode.methods) {
            if (!method.name.endsWith(suffix) || !method.desc.endsWith(")V")) {
                continue;
            }
            InsnList prefix = new InsnList();
            LabelNode continueLabel = new LabelNode();
            prefix.add(new MethodInsnNode(Opcodes.INVOKESTATIC, guardOwner, guardMethod, "()Z", false));
            prefix.add(new JumpInsnNode(Opcodes.IFNE, continueLabel));
            prefix.add(new InsnNode(Opcodes.RETURN));
            prefix.add(continueLabel);
            method.instructions.insert(prefix);
        }
    }
}
