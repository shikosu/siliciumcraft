package eu.teovidal.siliciumcraft.block;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import javax.annotation.Nullable;

import com.mojang.serialization.Codec;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.board.BoardCompiler;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.board.SignalNetworks;
import eu.teovidal.siliciumcraft.design.BoardCodecs;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.BoardStateTag;
import eu.teovidal.siliciumcraft.design.LogicCodecs;
import eu.teovidal.siliciumcraft.design.SchematicCodecs;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.board.AnalogBoard;
import eu.teovidal.siliciumcraft.sim.board.Board;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BoardState;
import eu.teovidal.siliciumcraft.sim.board.BoardStatus;
import eu.teovidal.siliciumcraft.sim.board.BoardStep;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.board.CompiledBoard;
import eu.teovidal.siliciumcraft.sim.board.Regulator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
    private static final String SCHEMATIC_KEY = "schematic";
    private static final String PINOUT_KEY = "pinout";
    private static final List<String> DESIGN_KEYS = List.of(LOGIC_KEY, SCHEMATIC_KEY, PINOUT_KEY);
    private static final String STATE_KEY = "state";
    private static final String REDSTONE_KEY = "redstone_out";
    /** Trois masques par face, dans l'ordre de {@link BusWord}. */
    private static final String BUS_KEY = "bus_out";
    private static final String LOAD_KEY = "load_ohm";
    private static final String SLOWDOWN_KEY = "slowdown";

    /** La consommation est mesurée une fois par seconde, au même tick pour toutes les cartes. */
    private static final int POWER_PERIOD_TICKS = 20;
    /** Écart de résistance en dessous duquel le réseau n'est pas recalculé (sans unité). */
    private static final double LOAD_TOLERANCE = 0.1;
    /**
     * Deux sorties opposées sur un conducteur : 5 V à travers leurs deux résistances de 50 Ω, donc
     * 50 mA, fournis par la carte qui impose le 1. En watts.
     */
    private static final double CONFLICT_W = 0.25;
    /**
     * Au chargement, la source peut être dans un chunk qui arrive plus tard. Une carte qui
     * fonctionnait attend donc le courant pendant 5 s avant de se croire coupée.
     */
    private static final int WAKE_UP_TICKS = 100;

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
    /** Plan que cette version du mod ne sait pas lire : réécrit tel quel, jamais effacé. */
    @Nullable
    private CompoundTag unreadableDesign;
    /**
     * État d'une carte analogique avant le calcul en cours. Celui-ci se fait sur un autre fil : une
     * sauvegarde pendant ce temps écrit cet état, qui correspond au plan.
     */
    @Nullable
    private BoardState snapshot;

    private long slowdown = 1;
    /** Sorties redstone par face ; sauvegardées pour que rien ne clignote au chargement. */
    private final int[] redstoneOut = new int[BoardFace.values().length];
    /** Ce que la carte pilote sur chaque face : seule copie lue par les bus, sauvegardée elle aussi. */
    private final BusWord[] busOut = new BusWord[BoardFace.values().length];
    private final int[] redstoneIn = new int[BoardFace.values().length];
    /** Ce que les autres cartes pilotent sur chaque face ; {@code null} si elle ne touche aucun bus. */
    private final BusWord[] busIn = new BusWord[BoardFace.values().length];
    /**
     * Conducteurs où une sortie de cette carte à 1 rencontre une autre sortie à 0, et l'inverse. Ce sont
     * des sommes sur les {@code readings} dernières lectures : un conflit peut clignoter.
     */
    private int conflictsHigh;
    private int conflictsLow;
    private int readings;
    /** Il y a eu au moins un conflit pendant la dernière période de mesure. */
    private boolean conflicting;
    /** Elle attend une autre carte ou un bus (voir {@code SignalNetworks.stalled}). */
    private boolean stalled;
    private boolean redstoneChanged = true;
    /** Le bloc a tourné : tous ses voisins sont à prévenir. */
    private boolean turned;
    /** Faux avant le premier calcul du réseau : 0 V voudrait dire « inconnu », pas « éteint ». */
    private boolean supplyKnown;
    private int wakeUpTicks;
    private double loadOhm = Regulator.inputOhm(0.0, 0.0);

    /** Durées de la période en cours, pour afficher la vitesse. */
    private long simulatedPs;
    private long requestedPs;
    private long powerPeriod;
    private double speed = 1.0;
    private double powerW;

    public PcbBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PCB.get(), pos, state);
        Arrays.fill(busOut, BusWord.NONE);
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

    /** Une carte tournée (clé d'un autre mod, {@code /setblock}) garde sa BlockEntity. */
    @Override
    @SuppressWarnings("deprecation") // dépréciée pour l'appel, pas pour la redéfinition
    public void setBlockState(BlockState newState) {
        turned |= getBlockState().getValue(PcbBlock.FACING) != newState.getValue(PcbBlock.FACING);
        redstoneChanged |= turned;
        super.setBlockState(newState);
        if (turned && level instanceof ServerLevel serverLevel) {
            BoardManager.get(serverLevel).turned(this);
        }
    }

    // ---- Un tick, dans l'ordre : prepare, readInputs, simulation, publish --------------

    /** Fait ce qu'il faut pour que la carte puisse avancer ; plusieurs ticks peuvent être nécessaires. */
    public void prepare() {
        if (!isWorkable() || !supplyKnown || !isSimulated()) {
            return;
        }
        if (wakeUpTicks > 0) {
            wakeUpTicks = voltageV() > 0.0 ? 0 : wakeUpTicks - 1;
        }
        if (board == null) {
            BoardCompiler.request(design, fingerprint).ifPresent(outcome -> {
                switch (outcome) {
                    case BoardCompiler.Ready ready -> start(ready.board());
                    case BoardCompiler.Refused refused -> refuse(refused.issue());
                }
            });
        }
    }

    /** @return vrai si la carte porte un plan qui peut fonctionner */
    public boolean isWorkable() {
        return design != null && defect == null;
    }

    /** @return vrai si cette carte devrait fonctionner, mais ne peut pas avancer pendant ce tick */
    public boolean isPaused() {
        return isWorkable() && (board == null || !supplyKnown || wakeUpTicks > 0 || !isSimulated());
    }

    /** @return vrai si elle est en pause, ou reliée à une carte ou à un bus en pause */
    public boolean isStalled() {
        return stalled;
    }

    public void setStalled(boolean stalled) {
        this.stalled = stalled;
    }

    private void start(CompiledBoard compiled) {
        try {
            board = savedState == null ? compiled.start(design.pinout()) : resume(compiled, savedState);
            board.setSlowdown(slowdown);
        } catch (IllegalArgumentException bug) { // ne doit jamais arrêter le serveur
            breakDown(bug);
        }
        savedState = null;
    }

    private void refuse(ErcIssue issue) {
        defect = issue;
        terminalChanged(); // elle ne consomme plus rien
    }

    /** La carte ne peut plus être calculée : elle s'arrête, avec une explication si on en a une. */
    private void breakDown(RuntimeException failure) {
        if (failure instanceof ErcException explained) {
            refuse(explained.issue());
        } else {
            SiliciumCraft.LOGGER.error("Panne de la carte en {}", worldPosition.toShortString(), failure);
            refuse(new ErcIssue(ErcIssue.Code.BAD_CIRCUIT, new GridPoint(0, 0), ""));
        }
    }

    private Board resume(CompiledBoard compiled, CompoundTag state) {
        try {
            return compiled.resume(design.pinout(), BoardStateTag.read(state));
        } catch (IllegalArgumentException damaged) {
            SiliciumCraft.LOGGER.warn("État de la carte en {} illisible, elle redémarre : {}",
                    worldPosition.toShortString(), damaged.toString());
            return compiled.start(design.pinout());
        }
    }

    public void readInputs() {
        snapshot = board instanceof AnalogBoard ? board.save() : null;
        board.setVcc(Regulator.outputV(voltageV()));
        if (redstoneChanged) {
            redstoneChanged = false;
            for (BoardFace face : BoardFace.values()) {
                redstoneIn[face.ordinal()] = redstoneFrom(PcbBlock.directionOf(getBlockState(), face));
            }
        }
        SignalNetworks signals = BoardManager.get((ServerLevel) level).signals();
        readings++;
        for (BoardFace face : BoardFace.values()) {
            Optional<BusWord> bus = signals.read(this, face);
            BusWord others = bus.orElse(BusWord.NONE);
            busIn[face.ordinal()] = bus.orElse(null);
            board.setBus(face, others);
            board.setRedstone(face, bus.isPresent() ? Board.NO_REDSTONE : redstoneIn[face.ordinal()]);
            conflictsHigh += Integer.bitCount(busOut[face.ordinal()].high() & others.low());
            conflictsLow += Integer.bitCount(busOut[face.ordinal()].low() & others.high());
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

    /** Un tick de plus est passé : la carte aurait dû simuler cette durée. */
    public void countTick() {
        requestedPs += Board.TICK_PS / slowdown;
    }

    /**
     * Transmet au monde le résultat d'un calcul.
     *
     * @param computed carte qui a fait ce calcul ; ignorée si elle a été remplacée entre-temps
     */
    public void publish(Board computed, BoardStep step) {
        if (isRemoved() || computed != board) {
            return; // cassée ou remplacée, par exemple par l'effet d'une autre carte
        }
        snapshot = null;
        if (step.failure() != null) {
            breakDown(step.failure());
            return;
        }
        simulatedPs += step.simulatedPs();
        if (step.changed()) {
            markChunkUnsaved();
        }
        List<Part> burnt = board.takeBurnt();
        if (!burnt.isEmpty()) {
            removeBurnt(burnt);
        }
        setLit(Regulator.outputV(voltageV()) >= BoardStatus.MIN_VCC_V);
        long period = level.getGameTime() / POWER_PERIOD_TICKS;
        if (period != powerPeriod) {
            powerPeriod = period;
            updateLoad();
        }
        int[] outputs = new int[redstoneOut.length];
        for (BoardFace face : BoardFace.values()) {
            outputs[face.ordinal()] = board.redstone(face);
            if (!board.bus(face).equals(busOut[face.ordinal()])) {
                busOut[face.ordinal()] = board.bus(face);
                markChunkUnsaved();
            }
        }
        emit(outputs);
    }

    /** @return vrai si cette carte n'est plus en état de fonctionner, mais émet encore */
    public boolean mustShutDown() {
        if (isWorkable()) {
            return false;
        }
        for (BoardFace face : BoardFace.values()) {
            if (redstoneOut(face) > 0 || !busOut(face).equals(BusWord.NONE)) {
                return true;
            }
        }
        return turned || getBlockState().getValue(PcbBlock.LIT);
    }

    public void shutDown() {
        setLit(false);
        Arrays.fill(busOut, BusWord.NONE);
        emit(new int[redstoneOut.length]);
    }

    /** Change les sorties et prévient les voisins, chacun une seule fois. */
    private void emit(int[] outputs) {
        if (turned) {
            turned = false;
            System.arraycopy(outputs, 0, redstoneOut, 0, outputs.length);
            markChunkUnsaved();
            for (Direction side : Direction.values()) {
                PcbBlock.notifyRedstone(level, worldPosition, getBlockState(), side);
            }
            return;
        }
        for (BoardFace face : BoardFace.values()) {
            if (outputs[face.ordinal()] != redstoneOut[face.ordinal()] && !isRemoved()) {
                redstoneOut[face.ordinal()] = outputs[face.ordinal()];
                markChunkUnsaved();
                PcbBlock.notifyRedstone(level, worldPosition, getBlockState(),
                        PcbBlock.directionOf(getBlockState(), face));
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

    /** Un composant grillé part en fumée : il disparaît aussi du plan que porte cette carte. */
    private void removeBurnt(List<Part> burnt) {
        design = design.without(burnt);
        fingerprint = design.fingerprint();
        markChunkUnsaved();
        if (level instanceof ServerLevel serverLevel) {
            double x = worldPosition.getX() + 0.5;
            double y = worldPosition.getY() + 0.25;
            double z = worldPosition.getZ() + 0.5;
            serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 12, 0.2, 0.1, 0.2, 0.01);
            serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y, z, 10, 0.2, 0.1, 0.2, 0.3);
            serverLevel.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS,
                    0.6F, 1.4F);
        }
    }

    private void updateLoad() {
        powerW = board.takePowerW() + CONFLICT_W * conflictsHigh / Math.max(1, readings);
        conflicting = conflictsHigh + conflictsLow > 0;
        conflictsHigh = 0;
        conflictsLow = 0;
        readings = 0;
        if (conflicting && level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.SMOKE, worldPosition.getX() + 0.5,
                    worldPosition.getY() + 0.25, worldPosition.getZ() + 0.5, 4, 0.3, 0.05, 0.3, 0.0);
        }
        speed = requestedPs == 0 ? 1.0 : Math.min(1.0, (double) simulatedPs / requestedPs);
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
        return isWorkable() ? new GridTerminal.Load(loadOhm) : GridTerminal.OPEN;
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

    /** @return ce que la carte pilote sur cette face, à la fin de son dernier calcul */
    public BusWord busOut(BoardFace face) {
        return busOut[face.ordinal()];
    }

    /** @return ce que fait la carte, si son plan et son alimentation sont corrects */
    public BoardStatus.State activity() {
        return board == null ? BoardStatus.State.COMPILING : stalled ? BoardStatus.State.WAITING
                : conflicting ? BoardStatus.State.CONFLICT : BoardStatus.State.RUNNING;
    }

    /** @return ce que lit cette face, bus et sorties de la carte réunis ; vide si aucun bus ne la touche */
    public Optional<BusWord> busIn(BoardFace face) {
        return Optional.ofNullable(busIn[face.ordinal()]).map(busOut(face)::merge);
    }

    public int redstoneOut(BoardFace face) {
        return redstoneOut[face.ordinal()];
    }

    public int redstoneIn(BoardFace face) {
        return redstoneIn[face.ordinal()];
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

    private void setDesign(@Nullable BoardDesign newDesign) {
        design = newDesign;
        fingerprint = newDesign == null ? "" : newDesign.fingerprint();
        board = null;
        defect = null;
        savedState = null;
        snapshot = null;
        unreadableDesign = null;
        redstoneChanged = true;
        wakeUpTicks = 0;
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
        setDesign(BoardStacks.assemble(input.get(ModDataComponents.LOGIC),
                input.get(ModDataComponents.SCHEMATIC), input.get(ModDataComponents.PINOUT)).orElse(null));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        switch (design) {
            case BoardDesign.Logic logic -> components.set(ModDataComponents.LOGIC, logic.design());
            case BoardDesign.Analog analog -> components.set(ModDataComponents.SCHEMATIC, analog.design());
            case null -> {
                return;
            }
        }
        components.set(ModDataComponents.PINOUT, design.pinout());
    }

    /** Le plan est déjà dans les components, et l'état de marche n'a pas de sens sur un item. */
    @Override
    @SuppressWarnings("deprecation") // dépréciée pour l'appel, pas pour la redéfinition
    public void removeComponentsFromTag(CompoundTag tag) {
        DESIGN_KEYS.forEach(tag::remove);
        List.of(STATE_KEY, REDSTONE_KEY, BUS_KEY, LOAD_KEY).forEach(tag::remove);
    }

    // ---- Sauvegarde -------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        switch (design) {
            case BoardDesign.Logic logic ->
                    tag.put(LOGIC_KEY, LogicCodecs.CODEC.encodeStart(ops, logic.design()).getOrThrow());
            case BoardDesign.Analog analog ->
                    tag.put(SCHEMATIC_KEY, SchematicCodecs.CODEC.encodeStart(ops, analog.design()).getOrThrow());
            case null -> { }
        }
        if (design != null) {
            tag.put(PINOUT_KEY, BoardCodecs.PINOUT.encodeStart(ops, design.pinout()).getOrThrow());
        } else if (unreadableDesign != null) {
            tag.merge(unreadableDesign);
        }
        if (snapshot != null) {
            tag.put(STATE_KEY, BoardStateTag.write(snapshot));
        } else if (board != null) {
            tag.put(STATE_KEY, BoardStateTag.write(board.save()));
        } else if (savedState != null) {
            tag.put(STATE_KEY, savedState); // déchargée avant la fin de la compilation
        }
        tag.putIntArray(REDSTONE_KEY, redstoneOut);
        tag.putIntArray(BUS_KEY, Arrays.stream(busOut)
                .flatMapToInt(word -> IntStream.of(word.low(), word.high(), word.unknown())).toArray());
        tag.putDouble(LOAD_KEY, loadOhm);
        tag.putLong(SLOWDOWN_KEY, slowdown);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        // L'empreinte est toujours recalculée : lue ici, elle pourrait désigner le plan d'un autre.
        setDesign(BoardStacks.assemble(read(LogicCodecs.CODEC, ops, tag, LOGIC_KEY),
                read(SchematicCodecs.CODEC, ops, tag, SCHEMATIC_KEY),
                read(BoardCodecs.PINOUT, ops, tag, PINOUT_KEY)).orElse(null));
        savedState = tag.contains(STATE_KEY) ? tag.getCompound(STATE_KEY) : null;
        wakeUpTicks = savedState == null ? 0 : WAKE_UP_TICKS;
        if (design == null && (tag.contains(LOGIC_KEY) || tag.contains(SCHEMATIC_KEY))) {
            unreadableDesign = new CompoundTag();
            DESIGN_KEYS.stream().filter(tag::contains)
                    .forEach(key -> unreadableDesign.put(key, tag.get(key).copy()));
        }
        int[] signals = tag.getIntArray(REDSTONE_KEY);
        for (int i = 0; i < redstoneOut.length; i++) {
            redstoneOut[i] = i < signals.length ? Math.clamp(signals[i], 0, Board.MAX_REDSTONE) : 0;
        }
        int[] masks = tag.getIntArray(BUS_KEY);
        for (int i = 0; i < busOut.length; i++) {
            busOut[i] = 3 * i + 2 < masks.length
                    ? new BusWord(masks[3 * i], masks[3 * i + 1], masks[3 * i + 2]) : BusWord.NONE;
        }
        double ohm = tag.getDouble(LOAD_KEY);
        loadOhm = ohm > 0.0 && Double.isFinite(ohm) ? ohm : Regulator.inputOhm(0.0, 0.0);
        slowdown = Math.clamp(tag.getLong(SLOWDOWN_KEY), 1, Board.MAX_SLOWDOWN);
        super.loadAdditional(tag, registries); // signale au réseau la nouvelle charge
    }

    /** @return la valeur lue ; {@code null} si elle est absente ou illisible */
    @Nullable
    private <T> T read(Codec<T> codec, RegistryOps<Tag> ops, CompoundTag tag, String key) {
        return !tag.contains(key) ? null : codec.parse(ops, tag.get(key))
                .resultOrPartial(error -> SiliciumCraft.LOGGER.error("Carte en {}, « {} » illisible : {}",
                        worldPosition.toShortString(), key, error))
                .orElse(null);
    }
}
