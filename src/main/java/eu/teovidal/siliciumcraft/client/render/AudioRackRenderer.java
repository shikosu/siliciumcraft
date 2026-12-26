package eu.teovidal.siliciumcraft.client.render;

import java.util.Optional;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import eu.teovidal.siliciumcraft.block.AudioRackView;
import eu.teovidal.siliciumcraft.block.RackGeometry;
import eu.teovidal.siliciumcraft.client.rack.CableCurve;
import eu.teovidal.siliciumcraft.client.rack.RackFace;
import eu.teovidal.siliciumcraft.client.rack.RackPalette;
import eu.teovidal.siliciumcraft.progression.AudioCodecs.ModuleType;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackModule;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Dessine sur la face avant d'un rack les façades des modules posés et leurs cordons, en aplats de couleur. La face
 * avant est celle de la propriété {@code facing} du bloc.
 */
public final class AudioRackRenderer<T extends BlockEntity & AudioRackView> implements BlockEntityRenderer<T> {

    private static final int VIEW_DISTANCE = 24;
    /** Écart entre deux couches d'aplats, pour qu'elles ne scintillent pas. */
    private static final double LAYER = 0.001;
    private static final double GAP = 1.0 / 128.0;
    private static final double JACK = 1.0 / 40.0;
    private static final double KNOB = 1.0 / 36.0;
    private static final double CABLE = 1.0 / 90.0;
    private static final double SAG = 0.06;

    public AudioRackRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(T rack, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        if (rack.getLevel() == null || !rack.getBlockState().hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return;
        }
        Direction front = rack.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        // Le bloc est plein : sa façade reçoit la lumière de la case devant elle.
        int frontLight = LevelRenderer.getLightColor(rack.getLevel(), rack.getBlockPos().relative(front));
        drawFace(rack.state(), front, pose, buffers.getBuffer(RenderType.textBackground()), frontLight);
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    /** Dessine la façade dans le repère du bloc. */
    public static void drawFace(RackState state, Direction front, PoseStack pose, VertexConsumer buffer, int light) {
        Painter painter = new Painter(front, pose, buffer, light);
        for (int slot = 0; slot < RackSettings.SLOTS; slot++) {
            Optional<RackModule> module = state.modules().get(slot);
            if (module.isPresent()) {
                module(painter, RackFace.slot(slot), module.get(), state, slot);
            }
        }
        for (RackSource source : RackSource.values()) {
            painter.square(RackFace.source(source), JACK, 2, RackPalette.signal(source.signal()));
        }
        for (RackSettings.Cable cable : state.settings().cables()) {
            RackModule target = state.modules().get(cable.to()).orElseThrow();
            double[] from = RackSource.of(cable.from()).map(RackFace::source).orElseGet(() -> output(cable.from()));
            cable(painter, from, input(RackFace.slot(cable.to()), target, cable.input()),
                    state.signalFrom(cable.from()));
        }
        int plugged = state.settings().outputSlot();
        if (plugged != RackSettings.NO_OUTPUT) {
            // La prise du rack est dans le cadre, à droite.
            double[] socket = {(RackGeometry.RIGHT + 1.0) / 2.0, RackGeometry.BOTTOM + GAP * 2};
            painter.square(socket, JACK, 4, RackPalette.HOLE);
            cable(painter, output(plugged), socket, state.modules().get(plugged).orElseThrow().output());
        }
    }

    private static void module(Painter painter, RackFace.Area area, RackModule module, RackState state, int slot) {
        double left = area.u() + GAP / 2;
        double right = area.u() + area.width() - GAP / 2;
        double bottom = area.v() + GAP / 2;
        double top = area.v() + area.height() - GAP / 2;
        painter.quad(left, bottom, right, top, 1, RackPalette.ALUMINIUM);
        painter.quad(left, top - area.height() / 6, right, top, 2,
                RackPalette.module(ModuleType.of(module.module())));
        int pots = module.pots().size();
        for (int pot = 0; pot < pots; pot++) {
            painter.square(area.at((pot + 0.5) / pots, 0.66), KNOB, 2, RackPalette.KNOB);
        }
        for (JackSignal signal : module.inputs()) {
            double[] jack = input(area, module, signal);
            painter.square(jack, JACK, 2, RackPalette.signal(signal));
            painter.square(jack, JACK / 2, 3, RackPalette.HOLE);
        }
        painter.square(output(slot), JACK, 2, RackPalette.signal(module.output()));
    }

    private static double[] input(RackFace.Area area, RackModule module, JackSignal signal) {
        return area.at((module.inputs().indexOf(signal) + 0.5) / module.inputs().size(), 0.40);
    }

    private static double[] output(int slot) {
        return RackFace.slot(slot).at(0.74, 0.15);
    }

    private static void cable(Painter painter, double[] from, double[] to, JackSignal signal) {
        // La courbe est calculée avec y vers le bas, comme à l'écran : v est donc opposé.
        double[][] curve = CableCurve.points(from[0], -from[1], to[0], -to[1], SAG, -GAP);
        int color = RackPalette.signal(signal);
        for (int i = 1; i < curve[0].length; i++) {
            painter.line(curve[0][i - 1], -curve[1][i - 1], curve[0][i], -curve[1][i], CABLE, 5, color);
        }
    }

    /** Quadrilatères dans le repère de la façade. */
    private record Painter(Direction front, PoseStack pose, VertexConsumer buffer, int light) {

        void quad(double u0, double v0, double u1, double v1, int layer, int color) {
            vertex(u0, v1, layer, color);
            vertex(u0, v0, layer, color);
            vertex(u1, v0, layer, color);
            vertex(u1, v1, layer, color);
        }

        void square(double[] middle, double side, int layer, int color) {
            quad(middle[0] - side / 2, middle[1] - side / 2, middle[0] + side / 2, middle[1] + side / 2, layer,
                    color);
        }

        void line(double u0, double v0, double u1, double v1, double width, int layer, int color) {
            double length = Math.max(1.0e-9, Math.hypot(u1 - u0, v1 - v0));
            double nu = -(v1 - v0) / length * width / 2;
            double nv = (u1 - u0) / length * width / 2;
            vertex(u0 + nu, v0 + nv, layer, color);
            vertex(u0 - nu, v0 - nv, layer, color);
            vertex(u1 - nu, v1 - nv, layer, color);
            vertex(u1 + nu, v1 + nv, layer, color);
        }

        private void vertex(double u, double v, int layer, int color) {
            double[] at = RackFace.toBlock(front, u, v, layer * LAYER);
            buffer.addVertex(pose.last(), (float) at[0], (float) at[1], (float) at[2]).setColor(color)
                    .setLight(light);
        }
    }
}
