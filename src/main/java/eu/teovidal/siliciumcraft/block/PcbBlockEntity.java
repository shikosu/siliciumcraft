package eu.teovidal.siliciumcraft.block;

import java.util.Optional;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.board.BoardCompiler;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.design.BoardCodecs;
import eu.teovidal.siliciumcraft.design.BoardStateTag;
import eu.teovidal.siliciumcraft.design.LogicCodecs;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.board.Board;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.BoardStep;
import eu.teovidal.siliciumcraft.sim.board.CompiledBoard;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.board.Regulator;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Carte posée : son plan, sa simulation et ses sorties.
 *
 * <pre>
 *   item (plan + brochage) ─► design ─► compilation (fil à part) ─► board, qui avance à chaque tick
 * </pre>
 *
 * Elle n'a pas de ticker : le {@link BoardManager} fait avancer toutes les cartes ensemble, pour
 * partager le budget de calcul et pour que toutes lisent leurs entrées au même instant.
 */
public class PcbBlockEntity extends GridDeviceBlockEntity {

    private static final String LOGIC_KEY = "logic";
    private static final String PINOUT_KEY = "pinout";
    private static final String STATE_KEY = "state";
    private static final String FINGERPRINT_KEY = "sha256";
    private static final String REDSTONE_KEY = "redstone_out";
    private static final String LOAD_KEY = "load_ohm";
    private static final String SLOWDOWN_KEY = "slowdown";

    /** La consommation est mesurée une fois par seconde, au même tick pour toutes les cartes. */
    private static final int POWER_PERIOD_TICKS = 20;
    /** Écart de résistance en dessous duquel le réseau n'est pas recalculé (sans unité). */
    private static final double LOAD_TOLERANCE = 0.1;
    /** Alimentation minimale pour que le voyant s'allume, en volts. */
    private static final double LIT_V = 4.5;

    @Nullable
    private BoardDesign design;
    private String fingerprint = "";
    /** {@code null} tant que la compilation n'est pas finie. */
    @Nullable
    private Board board;
    /** Raison pour laquelle ce plan ne peut pas fonctionner. */
    @Nullable
    private ErcIssue defect;
    /** État lu dans la sauvegarde, gardé jusqu'à ce que la carte soit compilée. */
    @Nullable
    private CompoundTag savedState;

    private long slowdown = 1;
    /** Sorties redstone par face ; sauvegardées pour que rien ne clignote au chargement. */
    private final int[] redstoneOut = new int[BoardFace.values().length];
    private boolean redstoneChanged = true;
    /** Faux avant le premier calcul du réseau : 0 V voudrait dire « inconnu », pas « éteint ». */
    private boolean supplyKnown;
    private double loadOhm = Regulator.inputOhm(0.0, 0.0);

    /** Durées de la seconde en cours, pour afficher la vitesse. */
    private long simulatedPs;
    private long requestedPs;
    private double speed = 1.0;
    private double powerW;

    public PcbBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PCB.get(), pos, state);
    }

    // ---- Inscription ------------------------------------------------------------------

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            BoardManager.get(serverLevel).add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel serverLevel) {
            BoardManager.get(serverLevel).remove(this);
        }
    }

    // ---- Un tick, dans l'ordre : prepare, readInputs, simulation, publish --------------

    /** @return la carte, si elle doit avancer pendant ce tick */
    public Optional<Board> prepare() {
        if (design == null || defect != null || !supplyKnown || !isSimulated()) {
            return Optional.empty();
        }
        if (board == null) {
            BoardCompiler.request(design, fingerprint).ifPresent(outcome -> {
                switch (outcome) {
                    case BoardCompiler.Ready ready -> board = start(ready.board());
                    case BoardCompiler.Refused refused -> defect = refused.issue();
                }
            });
        }
        return Optional.ofNullable(board);
    }

    private Board start(CompiledBoard compiled) {
        Board started = compiled.start(design.pinout());
        if (savedState != null) {
            try {
                started = compiled.resume(design.pinout(), BoardStateTag.read(savedState));
            } catch (IllegalArgumentException damaged) {
                SiliciumCraft.LOGGER.warn("État de la carte en {} illisible, elle redémarre : {}",
                        worldPosition.toShortString(), damaged.toString());
            }
            savedState = null;
        }
        started.setSlowdown(slowdown);
        return started;
    }

    public void readInputs() {
        board.setVcc(Regulator.outputV(voltageV()));
        if (redstoneChanged) {
            redstoneChanged = false;
            for (BoardFace face : BoardFace.values()) {
                board.setRedstone(face, redstoneFrom(PcbBlock.directionOf(getBlockState(), face)));
            }
        }
    }

    /** Même lecture qu'un répéteur : le signal du bloc voisin, ou la poudre même mal orientée. */
    private int redstoneFrom(Direction side) {
        BlockPos neighbor = worldPosition.relative(side);
        if (!level.isLoaded(neighbor)) {
            return 0;
        }
        BlockState state = level.getBlockState(neighbor);
        int wire = state.is(Blocks.REDSTONE_WIRE) ? state.getValue(RedStoneWireBlock.POWER) : 0;
        return Math.max(wire, level.getSignal(neighbor, side));
    }

    /** Transmet au monde le résultat du tick. */
    public void publish(BoardStep step) {
        if (isRemoved()) {
            return; // cassée par l'effet d'une autre carte, pendant ce même tick
        }
        simulatedPs += step.simulatedPs();
        requestedPs += Board.TICK_PS / slowdown;
        if (step.spent() > 0) {
            markChunkUnsaved();
        }
        setLit(Regulator.outputV(voltageV()) >= LIT_V);
        if (level.getGameTime() % POWER_PERIOD_TICKS == 0) {
            updateLoad();
        }
        for (BoardFace face : BoardFace.values()) {
            int signal = board.redstone(face);
            if (signal != redstoneOut[face.ordinal()]) {
                redstoneOut[face.ordinal()] = signal;
                markChunkUnsaved();
                PcbBlock.notifyRedstone(level, worldPosition, getBlockState(),
                        PcbBlock.directionOf(getBlockState(), face));
                if (isRemoved()) {
                    return;
                }
            }
        }
    }

    private void setLit(boolean lit) {
        if (getBlockState().getValue(PcbBlock.LIT) != lit) {
            // UPDATE_KNOWN_SHAPE : ne consulte pas les voisins, donc ne charge aucun chunk.
            level.setBlock(worldPosition, getBlockState().setValue(PcbBlock.LIT, lit),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private void updateLoad() {
        powerW = board.takePowerW();
        speed = requestedPs == 0 ? 1.0 : (double) simulatedPs / requestedPs;
        simulatedPs = 0;
        requestedPs = 0;
        double ohm = Regulator.inputOhm(voltageV(), powerW);
        if (Math.abs(ohm / loadOhm - 1.0) > LOAD_TOLERANCE) {
            loadOhm = ohm;
            terminalChanged();
        }
    }

    @Override
    public GridTerminal terminal() {
        return design == null ? GridTerminal.OPEN : new GridTerminal.Load(loadOhm);
    }

    @Override
    protected void onGridSolved(double voltageV, double currentA) {
        super.onGridSolved(voltageV, currentA);
        supplyKnown = true;
    }

    // ---- Accès --------------------------------------------------------------------------

    public Optional<BoardDesign> design() {
        return Optional.ofNullable(design);
    }

    int redstoneOut(BoardFace face) {
        return redstoneOut[face.ordinal()];
    }

    void redstoneChanged() {
        redstoneChanged = true;
    }

    public Optional<ErcIssue> defect() {
        return Optional.ofNullable(defect);
    }

    public Optional<Board> board() {
        return Optional.ofNullable(board);
    }

    /** @return durée simulée / durée demandée pendant la dernière seconde, de 0 à 1 */
    public double speed() {
        return speed;
    }

    /** @return puissance moyenne des circuits, en watts, sans la perte du régulateur */
    public double powerW() {
        return powerW;
    }

    public long slowdown() {
        return slowdown;
    }

    public void setSlowdown(long factor) {
        slowdown = Math.clamp(factor, 1, Board.MAX_SLOWDOWN);
        if (board != null) {
            board.setSlowdown(slowdown);
        }
        markChunkUnsaved();
    }

    private void setDesign(@Nullable BoardDesign newDesign, String newFingerprint) {
        design = newDesign;
        fingerprint = newFingerprint;
        board = null;
        defect = null;
        savedState = null;
        redstoneChanged = true;
        terminalChanged();
    }

    // ---- Item ↔ bloc ----------------------------------------------------------------------

    /**
     * Notion Minecraft : à la pose, les data components de l'item sont proposés à la BlockEntity ici ;
     * à la casse, le butin les relit par {@link #collectImplicitComponents}.
     */
    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        LogicDesign logic = input.get(ModDataComponents.LOGIC);
        BoardDesign placed = logic == null ? null
                : input.getOrDefault(ModDataComponents.PINOUT, Pinout.EMPTY).complete(BoardPort.of(logic))
                        .map(pinout -> new BoardDesign.Logic(logic, pinout)).orElse(null);
        setDesign(placed, placed == null ? "" : placed.fingerprint());
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (design instanceof BoardDesign.Logic logic) {
            components.set(ModDataComponents.LOGIC, logic.design());
            components.set(ModDataComponents.PINOUT, logic.pinout());
        }
    }

    /** Ces données sont déjà des components : inutile de les copier en plus sur l'item. */
    @Override
    @SuppressWarnings("deprecation") // dépréciée pour l'appel, pas pour la redéfinition
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove(LOGIC_KEY);
        tag.remove(PINOUT_KEY);
    }

    // ---- Sauvegarde -------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (design instanceof BoardDesign.Logic logic) {
            RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
            tag.put(LOGIC_KEY, LogicCodecs.CODEC.encodeStart(ops, logic.design()).getOrThrow());
            tag.put(PINOUT_KEY, BoardCodecs.PINOUT.encodeStart(ops, logic.pinout()).getOrThrow());
            tag.putString(FINGERPRINT_KEY, fingerprint);
        }
        if (board != null) {
            tag.put(STATE_KEY, BoardStateTag.write(board.save()));
        } else if (savedState != null) {
            tag.put(STATE_KEY, savedState); // déchargée avant la fin de la compilation
        }
        tag.putIntArray(REDSTONE_KEY, redstoneOut);
        tag.putDouble(LOAD_KEY, loadOhm);
        tag.putLong(SLOWDOWN_KEY, slowdown);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        LogicDesign logic = tag.contains(LOGIC_KEY) ? LogicCodecs.CODEC.parse(ops, tag.get(LOGIC_KEY))
                .resultOrPartial(error -> SiliciumCraft.LOGGER.error("Plan de carte illisible : {}", error))
                .orElse(null) : null;
        if (logic == null) {
            setDesign(null, "");
        } else {
            Pinout pinout = BoardCodecs.PINOUT.parse(ops, tag.get(PINOUT_KEY)).result().orElse(Pinout.EMPTY);
            pinout.complete(BoardPort.of(logic)).ifPresent(complete -> {
                BoardDesign loaded = new BoardDesign.Logic(logic, complete);
                String saved = tag.getString(FINGERPRINT_KEY);
                setDesign(loaded, saved.isEmpty() ? loaded.fingerprint() : saved);
            });
        }
        savedState = tag.contains(STATE_KEY) ? tag.getCompound(STATE_KEY) : null;
        int[] signals = tag.getIntArray(REDSTONE_KEY);
        System.arraycopy(signals, 0, redstoneOut, 0, Math.min(signals.length, redstoneOut.length));
        double ohm = tag.getDouble(LOAD_KEY);
        loadOhm = ohm > 0.0 && Double.isFinite(ohm) ? ohm : Regulator.inputOhm(0.0, 0.0);
        slowdown = Math.clamp(tag.getLong(SLOWDOWN_KEY), 1, Board.MAX_SLOWDOWN);
        super.loadAdditional(tag, registries); // signale au réseau la nouvelle charge
    }
}
