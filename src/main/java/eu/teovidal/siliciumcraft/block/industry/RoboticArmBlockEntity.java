package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.menu.RoboticArmMenu;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.industry.ArmPose;
import eu.teovidal.siliciumcraft.sim.industry.ControlPins;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bras robotisé. Il répète des mouvements appris : aller à la prise, saisir, aller à la dépose, lâcher.
 *
 * <p>En Manuel, le bouton Cycle demande un seul mouvement. En Distance, il enchaîne tant que {@code RUN}
 * vaut 1 ; {@code SEL} choisit le mouvement de 1 à 6, et 0 laisse le bras prendre le premier possible.
 */
public class RoboticArmBlockEntity extends ControlledGridBlockEntity implements MenuProvider, Supervised {

    /** Mouvements qu'un bras peut apprendre. */
    public static final int MAX_MOVES = 6;
    /** Tension nominale, en volts. */
    public static final double NOMINAL_V = 24.0;
    /** Puissance pendant un mouvement, en watts. */
    public static final double NOMINAL_W = 60.0;

    /** Hauteur de l'épaule, en blocs, comme dans le modèle. */
    public static final double SHOULDER_HEIGHT = 14.0 / 16.0;
    /** Du poignet à la pièce tenue, en blocs, comme dans le modèle. */
    public static final double TOOL_LENGTH = 8.0 / 16.0;
    /** Épaisseur laissée à la pièce sous la pince, en blocs. */
    public static final double PIECE_CLEARANCE = 0.12;

    private static final double TICKS_PER_SECOND = 20.0;
    /** Attente avant de chercher à nouveau un mouvement possible, en ticks ; elle double à chaque échec. */
    private static final int MIN_RETRY_TICKS = 4;
    private static final int MAX_RETRY_TICKS = 20;
    /** Changement de vitesse trop faible pour prévenir le client (sans unité). */
    private static final double SPEED_STEP = 0.05;

    private static final String MOVES_KEY = "moves";
    private static final String MOTION_KEY = "motion";
    private static final String HELD_KEY = "held";
    private static final String REMOTE_KEY = "remote";
    private static final String STATUS_KEY = "status";

    private static final Codec<ArmPose> POSE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("yaw").forGetter(ArmPose::yawRad),
            Codec.DOUBLE.fieldOf("shoulder").forGetter(ArmPose::shoulderRad),
            Codec.DOUBLE.fieldOf("elbow").forGetter(ArmPose::elbowRad)
    ).apply(instance, ArmPose::new));

    /** Étapes d'un mouvement. */
    private enum Phase { REST, TO_PICK, TO_PLACE }

    /**
     * Trajet en cours, ou dernier trajet au repos.
     *
     * @param progress temps écoulé, en ticks à pleine puissance
     * @param speed    part de la puissance nominale reçue
     */
    private record Motion(Phase phase, int move, ArmPose from, ArmPose to, double progress, double duration,
                          double speed) {

        static final Codec<Motion> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, Phase.values().length - 1).fieldOf("phase").forGetter(m -> m.phase.ordinal()),
                Codec.intRange(0, MAX_MOVES - 1).fieldOf("move").forGetter(Motion::move),
                POSE_CODEC.fieldOf("from").forGetter(Motion::from),
                POSE_CODEC.fieldOf("to").forGetter(Motion::to),
                Codec.DOUBLE.fieldOf("progress").forGetter(Motion::progress),
                Codec.DOUBLE.fieldOf("duration").forGetter(Motion::duration),
                Codec.DOUBLE.fieldOf("speed").forGetter(Motion::speed)
        ).apply(instance, (phase, move, from, to, progress, duration, speed) ->
                new Motion(Phase.values()[phase], move, from, to, progress, duration, speed)));

        static Motion rest(ArmPose pose) {
            return new Motion(Phase.REST, 0, pose, pose, 1, 1, 0);
        }

        Motion advanced(double newSpeed) {
            return new Motion(phase, move, from, to, Math.min(duration, progress + newSpeed), duration, newSpeed);
        }

        boolean isOver() {
            return progress >= duration;
        }

        ArmPose pose(double partialTick) {
            return from.towards(to, (progress + speed * partialTick) / duration);
        }
    }

    private final SupervisorLink supervisor = new SupervisorLink();
    private final List<ArmMove> moves = new ArrayList<>();
    private Motion motion;
    private ItemStack held = ItemStack.EMPTY;
    private boolean remote;
    /** Un cycle a été demandé par le bouton. */
    private boolean cycleRequested;
    private ArmStatus status = ArmStatus.NO_MOVES;

    private long searchAt;
    private int retryTicks = MIN_RETRY_TICKS;
    /** Mouvement possible trouvé à la dernière recherche ; −1 s'il n'y en a pas. */
    private int possible = -1;
    private int lastMove = -1;
    private int lastSelect;
    private double sentSpeed;
    private boolean drawing;

    public RoboticArmBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ROBOTIC_ARM.get(), pos, state);
        // Au repos, le bras se replie du côté opposé à sa prise.
        double yaw = Math.toRadians(state.getValue(RoboticArmBlock.FACING).toYRot() + 180.0);
        motion = Motion.rest(new ArmPose(yaw, ArmPose.REST.shoulderRad(), ArmPose.REST.elbowRad()));
    }

    // ---- Accès -----------------------------------------------------------------------------------

    public List<ArmMove> moves() {
        return List.copyOf(moves);
    }

    public boolean isRemote() {
        return remote;
    }

    public ArmStatus status() {
        return status;
    }

    public ItemStack held() {
        return held;
    }

    public ArmPose pose(double partialTick) {
        return motion.pose(partialTick);
    }

    /** @return la pose qui amène la pince au-dessus de ce bloc ; vide s'il est trop loin, ou sous le bras */
    public Optional<ArmPose> reach(BlockPos target) {
        BlockPos offset = target.subtract(worldPosition);
        if (offset.getX() == 0 && offset.getZ() == 0) {
            return Optional.empty();
        }
        double height = offset.getY() + new ItemEndpoint(level, target).surface() + PIECE_CLEARANCE + TOOL_LENGTH
                - SHOULDER_HEIGHT;
        return ArmPose.reaching(offset.getX(), height, offset.getZ());
    }

    /** @return vrai si le bras peut prendre ou déposer dans ce bloc */
    public boolean canUse(BlockPos target) {
        return new ItemEndpoint(level, target).exists();
    }

    // ---- Apprentissage et écran --------------------------------------------------------------------

    /** Apprend un mouvement, en positions du monde. @return faux si la mémoire est pleine */
    public boolean teach(BlockPos pick, BlockPos place) {
        if (moves.size() >= MAX_MOVES) {
            return false;
        }
        moves.add(new ArmMove(pick.subtract(worldPosition), place.subtract(worldPosition), ItemStack.EMPTY));
        movesChanged();
        return true;
    }

    public void forget(int index) {
        if (index >= 0 && index < moves.size()) {
            if (motion.phase() != Phase.REST) {
                stop();
            }
            moves.remove(index);
            movesChanged();
        }
    }

    public void setFilter(int index, ItemStack filter) {
        if (index >= 0 && index < moves.size()) {
            moves.set(index, moves.get(index).withFilter(filter));
            movesChanged();
        }
    }

    public void toggleRemote() {
        remote = !remote;
        cycleRequested = false;
        sync();
    }

    public void requestCycle() {
        cycleRequested = !remote && !moves.isEmpty();
        searchAgain();
    }

    private void movesChanged() {
        searchAgain();
        lastMove = -1;
        sync();
    }

    /** Abandonne le trajet ; la pièce tenue tombe au pied du bras. */
    private void stop() {
        dropHeld();
        motion = Motion.rest(motion.pose(0));
        cycleRequested = false;
    }

    // ---- Fonctionnement ------------------------------------------------------------------------------

    @Override
    public GridTerminal terminal() {
        return drawing ? GridTerminal.Load.fromRating(NOMINAL_V, NOMINAL_W) : GridTerminal.OPEN;
    }

    /**
     * Pour les tutoriels : va vers un bloc en un temps donné, sans rien simuler.
     *
     * @param carried pièce tenue pendant le trajet
     */
    public void demonstrate(BlockPos target, ItemStack carried, int ticks) {
        held = carried;
        reach(target).ifPresent(pose -> motion = new Motion(Phase.TO_PICK, 0, motion.pose(0), pose, 0, ticks, 1));
    }

    void clientTick() {
        if (motion.phase() != Phase.REST) {
            motion = motion.advanced(motion.speed());
        }
    }

    void serverTick() {
        ArmStatus before = status;
        Phase phaseBefore = motion.phase();
        ItemStack heldBefore = held;
        status = work();
        boolean nowDrawing = status == ArmStatus.WORKING || status == ArmStatus.NO_POWER;
        if (nowDrawing != drawing) {
            drawing = nowDrawing;
            terminalChanged();
        }
        show(RoboticArmBlock.LIT, status == ArmStatus.WORKING);
        publish(status == ArmStatus.READY, motion.phase() != Phase.REST, status == ArmStatus.BLOCKED,
                status == ArmStatus.NO_POWER || status == ArmStatus.NO_MOVES);
        if (status != before || motion.phase() != phaseBefore || held != heldBefore
                || Math.abs(motion.speed() - sentSpeed) > SPEED_STEP) {
            sync();
        } else if (motion.phase() != Phase.REST) {
            markChunkUnsaved();
        }
    }

    private ArmStatus work() {
        if (motion.phase() == Phase.REST) {
            dropHeld(); // sauvegarde abîmée : une pièce sans trajet n'a plus où aller
        }
        if (moves.isEmpty()) {
            return ArmStatus.NO_MOVES;
        }
        if (motion.phase() == Phase.REST) {
            return rest();
        }
        if (!motion.isOver()) {
            double speed = speedFor(NOMINAL_W);
            motion = motion.advanced(speed);
            return speed > 0 || !drawing ? ArmStatus.WORKING : ArmStatus.NO_POWER;
        }
        return motion.phase() == Phase.TO_PICK ? grab() : release();
    }

    /** Au repos : cherche un mouvement possible, et le commence si on le demande. */
    private ArmStatus rest() {
        ControlPins.Command order = remote ? orders() : new ControlPins.Command(cycleRequested, 0);
        long now = level.getGameTime();
        if (now >= searchAt || order.select() != lastSelect) {
            lastSelect = order.select();
            possible = findMove(lastSelect);
            retryTicks = possible >= 0 ? MIN_RETRY_TICKS : Math.min(MAX_RETRY_TICKS, 2 * retryTicks);
            searchAt = now + retryTicks;
        }
        if (possible < 0) {
            cycleRequested = false; // un appui sur le bouton ne reste pas en attente
            return ArmStatus.WAITING;
        }
        if (!order.run()) {
            return ArmStatus.READY;
        }
        lastMove = possible;
        possible = -1;
        searchAgain();
        return go(Phase.TO_PICK, lastMove, moves.get(lastMove).pick());
    }

    private void searchAgain() {
        searchAt = 0;
        retryTicks = MIN_RETRY_TICKS;
    }

    /**
     * Les deux côtés du socle portent le même connecteur : leurs mots se réunissent. Un poste de supervision
     * fait travailler ses bras tant qu'une commande est en cours.
     */
    private ControlPins.Command orders() {
        Direction side = getBlockState().getValue(RoboticArmBlock.FACING).getClockWise();
        ControlPins.Command wired = ControlPins.read(received(side).merge(received(side.getOpposite())));
        SupervisionStationBlockEntity station = supervisor.get(level);
        return new ControlPins.Command(wired.run() || station != null && station.isBusy(), wired.select());
    }

    @Override
    public SupervisorLink supervisor() {
        return supervisor;
    }

    @Override
    public Component report() {
        return status.text();
    }

    @Override
    public boolean isHoldingWork() {
        return !held.isEmpty();
    }

    private BusWord received(Direction side) {
        return Connector.read((ServerLevel) level, this, side).orElse(BusWord.NONE);
    }

    /** @param select 1 à 6 : ce mouvement seulement ; 0 : le premier possible après le dernier fait */
    private int findMove(int select) {
        if (select > 0) {
            return select <= moves.size() && !transfer(moves.get(select - 1), true).isEmpty() ? select - 1 : -1;
        }
        for (int i = 1; i <= moves.size(); i++) {
            int index = Math.floorMod(lastMove + i, moves.size());
            if (!transfer(moves.get(index), true).isEmpty()) {
                return index;
            }
        }
        return -1;
    }

    /** Prend à la source ce que la dépose accepte. @return ce qui est pris, ou le serait */
    private ItemStack transfer(ArmMove move, boolean simulate) {
        ItemEndpoint source = new ItemEndpoint(level, worldPosition.offset(move.pick()));
        ItemEndpoint target = new ItemEndpoint(level, worldPosition.offset(move.place()));
        List<ItemStack> refused = new ArrayList<>(); // un coffre plein ne se parcourt qu'une fois par sorte d'objet
        ItemStack offer = source.take(stack -> move.takes(stack) && isWanted(target, stack, refused),
                ItemPorts.LIFT_LIMIT, true);
        int count = offer.isEmpty() ? 0 : accepted(target, offer);
        if (count == 0) {
            return ItemStack.EMPTY;
        }
        return simulate ? offer.copyWithCount(count)
                : source.take(stack -> ItemStack.isSameItemSameComponents(stack, offer), count, false);
    }

    private static boolean isWanted(ItemEndpoint target, ItemStack stack, List<ItemStack> refused) {
        if (refused.stream().anyMatch(other -> ItemStack.isSameItemSameComponents(other, stack))) {
            return false;
        }
        if (accepted(target, stack) > 0) {
            return true;
        }
        refused.add(stack);
        return false;
    }

    private static int accepted(ItemEndpoint target, ItemStack stack) {
        ItemStack lifted = stack.copyWithCount(Math.min(stack.getCount(), ItemPorts.liftLimit(stack)));
        return lifted.getCount() - target.put(lifted, true).getCount();
    }

    /** Commence un trajet vers un bloc, s'il est toujours à portée. */
    private ArmStatus go(Phase phase, int move, BlockPos offset) {
        Optional<ArmPose> target = reach(worldPosition.offset(offset));
        if (target.isEmpty()) {
            stop();
            return ArmStatus.WAITING;
        }
        ArmPose from = motion.pose(0);
        motion = new Motion(phase, move, from, target.get(), 0, from.secondsTo(target.get()) * TICKS_PER_SECOND, 0);
        return ArmStatus.WORKING;
    }

    private ArmStatus grab() {
        ArmMove move = moves.get(motion.move());
        held = transfer(move, false);
        if (held.isEmpty()) { // partie entre-temps
            motion = Motion.rest(motion.to());
            return ArmStatus.WAITING;
        }
        return go(Phase.TO_PLACE, motion.move(), move.place());
    }

    private ArmStatus release() {
        long now = level.getGameTime();
        if (status == ArmStatus.BLOCKED && now < searchAt) {
            return ArmStatus.BLOCKED;
        }
        searchAt = now + MIN_RETRY_TICKS;
        ItemEndpoint target = new ItemEndpoint(level, worldPosition.offset(moves.get(motion.move()).place()));
        held = target.put(held, false);
        if (!held.isEmpty()) {
            return ArmStatus.BLOCKED;
        }
        held = ItemStack.EMPTY;
        motion = Motion.rest(motion.to());
        cycleRequested = false;
        searchAgain();
        return ArmStatus.READY;
    }

    void dropContents() {
        dropHeld();
    }

    private void dropHeld() {
        if (!held.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + SHOULDER_HEIGHT,
                    worldPosition.getZ(), held);
            held = ItemStack.EMPTY;
        }
    }

    // ---- Connecteur et écran ---------------------------------------------------------------------------

    @Override
    public boolean hasPins(Direction side) {
        return ((RoboticArmBlock) getBlockState().getBlock()).connectsToSignals(getBlockState(), side);
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new RoboticArmMenu(containerId, inventory, worldPosition);
    }

    // ---- Sauvegarde et envoi au client ---------------------------------------------------------------------

    private void sync() {
        sentSpeed = motion.speed();
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        ArmMove.CODEC.listOf().encodeStart(ops, moves).ifSuccess(list -> tag.put(MOVES_KEY, list));
        Motion.CODEC.encodeStart(ops, motion).ifSuccess(value -> tag.put(MOTION_KEY, value));
        tag.put(HELD_KEY, held.saveOptional(registries));
        tag.putBoolean(REMOTE_KEY, remote);
        tag.putInt(STATUS_KEY, status.ordinal());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        moves.clear();
        // Partiel : un filtre illisible, d'un mod retiré par exemple, n'emporte pas les autres mouvements.
        ArmMove.CODEC.listOf().parse(ops, tag.get(MOVES_KEY)).resultOrPartial().orElse(List.of()).stream()
                .limit(MAX_MOVES).forEach(moves::add);
        Motion.CODEC.parse(ops, tag.get(MOTION_KEY)).result()
                .filter(saved -> saved.phase() == Phase.REST || saved.move() < moves.size())
                .ifPresent(saved -> motion = saved);
        held = ItemStack.parseOptional(registries, tag.getCompound(HELD_KEY));
        remote = tag.getBoolean(REMOTE_KEY);
        status = ArmStatus.values()[Math.clamp(tag.getInt(STATUS_KEY), 0, ArmStatus.values().length - 1)];
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
