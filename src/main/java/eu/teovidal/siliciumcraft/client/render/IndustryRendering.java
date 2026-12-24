package eu.teovidal.siliciumcraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.industry.ArmMove;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.item.TeachState;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.silicon.ChipPackage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Déclare les rendus animés de l'industrie, et montre les positions apprises d'un bras. */
@EventBusSubscriber(modid = SiliciumCraft.MODID, value = Dist.CLIENT)
final class IndustryRendering {

    /** Propriété lue par {@code models/item/chip.json}. */
    private static final ResourceLocation QFP_PROPERTY =
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "qfp");

    /** Propriété lue par {@code models/item/wafer_pod.json}. */
    private static final ResourceLocation LOADED_PROPERTY =
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "loaded");

    /** Couleurs des cadres, RVB. */
    private static final int ARM_COLOR = 0xFFFFFF;
    private static final int PICK_COLOR = 0xFF9A1A;
    private static final int PLACE_COLOR = 0x3399FF;
    /** Prise déjà montrée, qui attend sa dépose. */
    private static final int PENDING_COLOR = 0xFFFF33;
    /** Marge autour des blocs encadrés, en blocs. */
    private static final double FRAME_MARGIN = 0.01;

    private IndustryRendering() {
        // Classe utilitaire : pas d'instance.
    }

    @SubscribeEvent
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.CONVEYOR.get(), ConveyorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CONVEYOR_SORTER.get(),
                context -> new SorterRenderer(new ConveyorRenderer(context)));
        event.registerBlockEntityRenderer(ModBlockEntities.ROBOTIC_ARM.get(), RoboticArmRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ASSEMBLY_MACHINE.get(), AssemblyRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.HOIST_DOCK.get(), HoistRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.AUDIO_RACK.get(), AudioRackRenderer::new);
    }

    /** Aucun bloc ne cite les pièces mobiles : il faut demander leur chargement. */
    @SubscribeEvent
    static void onRegisterModels(ModelEvent.RegisterAdditional event) {
        RoboticArmRenderer.PARTS.forEach(event::register);
        AssemblyRenderer.PARTS.forEach(event::register);
        HoistRenderer.PARTS.forEach(event::register);
        event.register(MovingParts.POD_CLOSED);
        event.register(MovingParts.POD_EMPTY);
    }

    @SubscribeEvent
    static void onRegisterDecorations(RegisterItemDecorationsEvent event) {
        event.register(ModItems.COMPONENT_REEL, new ReelDecorator());
    }

    /**
     * Une puce en boîtier QFP et une boîte pleine ont leur propre dessin : le modèle de l'item lit ces propriétés.
     * {@code enqueueWork} les déclare sur le fil principal, car le jeu prépare les mods en parallèle.
     */
    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(ModItems.CHIP.get(), QFP_PROPERTY,
                (stack, level, entity, seed) -> {
                    SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
                    return chip != null && chip.box() == ChipPackage.QFP ? 1 : 0;
                }));
        event.enqueueWork(() -> ItemProperties.register(ModItems.WAFER_POD.get(), LOADED_PROPERTY,
                (stack, level, entity, seed) -> stack.has(ModDataComponents.POD) ? 1 : 0));
    }

    /** Boîtier en main : encadre le bras relié en blanc, les prises en orange, les déposes en bleu. */
    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || player == null) {
            return;
        }
        TeachState state = player.getMainHandItem().get(ModDataComponents.TEACHING);
        if (state == null || !state.arm().dimension().equals(player.level().dimension())
                || !(player.level().getBlockEntity(state.arm().pos()) instanceof RoboticArmBlockEntity arm)) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        BlockPos origin = arm.getBlockPos();
        frame(pose, lines, origin, ARM_COLOR);
        for (ArmMove move : arm.moves()) {
            frame(pose, lines, origin.offset(move.pick()), PICK_COLOR);
            frame(pose, lines, origin.offset(move.place()), PLACE_COLOR);
        }
        state.pick().ifPresent(pick -> frame(pose, lines, pick, PENDING_COLOR));
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    private static void frame(PoseStack pose, VertexConsumer lines, BlockPos pos, int color) {
        LevelRenderer.renderLineBox(pose, lines, new AABB(pos).inflate(FRAME_MARGIN),
                FastColor.ARGB32.red(color) / 255F, FastColor.ARGB32.green(color) / 255F,
                FastColor.ARGB32.blue(color) / 255F, 1);
    }
}
