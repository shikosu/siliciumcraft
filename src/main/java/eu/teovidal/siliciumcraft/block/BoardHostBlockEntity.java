package eu.teovidal.siliciumcraft.block;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.board.AmbientReader;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.board.SignalDevice;
import eu.teovidal.siliciumcraft.board.SignalNetworks;
import eu.teovidal.siliciumcraft.design.BoardStateTag;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.sim.board.Board;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BoardState;
import eu.teovidal.siliciumcraft.sim.board.BoardStatus;
import eu.teovidal.siliciumcraft.sim.board.BoardStep;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.board.LogicBoard;
import eu.teovidal.siliciumcraft.sim.schematic.Ambient;
import eu.teovidal.siliciumcraft.sim.schematic.SensorParts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bloc qui fait vivre un {@link Board} dans le monde : alimentation, bus, redstone, mesure de la
 * puissance et sauvegarde de l'état. Une classe fille dit seulement d'où vient la carte : d'un plan
 * ({@link PcbBlockEntity}) ou des cartes d'un châssis.
 *
 * <p>Elle n'a pas de ticker : le {@link BoardManager} fait avancer toutes les cartes ensemble, pour
 * partager le budget de calcul et pour que toutes lisent leurs entrées au même instant.
 */
public abstract class BoardHostBlockEntity extends GridDeviceBlockEntity implements SignalDevice {

    private static final String STATE_KEY = "state";
    private static final String REDSTONE_KEY = "redstone_out";
    /** Trois masques par face, dans l'ordre de {@link BusWord}. */
    private static final String BUS_KEY = "bus_out";
    private static final String LOAD_KEY = "load_ohm";
    private static final String SLOWDOWN_KEY = "slowdown";
    private static final List<String> RUNNING_KEYS = List.of(STATE_KEY, REDSTONE_KEY, BUS_KEY, LOAD_KEY);

    /** Les capteurs relisent le monde deux fois par seconde : la lumière et la chaleur changent lentement. */
    private static final int AMBIENT_PERIOD_TICKS = 10;
    /** Ambiance donnée à une grandeur qu'aucun capteur ne mesure : elle n'est pas lue dans le monde. */
    private static final double UNREAD_LX = 0.0;
    private static final double UNREAD_C = 25.0;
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

    /** Dernière ambiance lue ; {@code null} pour la relire au prochain calcul. */
    @Nullable
    private Ambient ambient;
    private long ambientSlot;
    /** Grandeurs qu'un capteur de la carte lit : l'écran n'affiche que celles-là. */
    private boolean readsLight;
    private boolean readsTemperature;

    /** {@code null} tant que la carte n'est pas prête. */
    @Nullable
    private Board board;
    /** État lu dans la sauvegarde, gardé jusqu'à ce que la carte soit prête. */
    @Nullable
    private CompoundTag savedState;
    /**
     * État d'une carte avant le calcul en cours, s'il se fait sur un autre fil : une sauvegarde pendant ce
     * temps écrit cet état, qui correspond à ce que le bloc a publié.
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
    private double loadOhm = BoardSupply.LOGIC_5V.inputOhm(0.0, 0.0);

    /** Durées de la période en cours, pour afficher la vitesse. */
    private long simulatedPs;
    private long requestedPs;
    private long powerPeriod;
    private double speed = 1.0;
    private double powerW;

    protected BoardHostBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        Arrays.fill(busOut, BusWord.NONE);
    }

    // ---- À écrire par chaque bloc -----------------------------------------------------

    /** @return vrai si ce bloc porte de quoi fonctionner */
    public abstract boolean isWorkable();

    /** Prépare la carte, puis appelle {@link #start}. Rappelée à chaque tick tant qu'elle n'est pas prête. */
    protected abstract void requestBoard();

    /** La carte ne peut plus être calculée ; {@link #isWorkable} doit ensuite répondre faux. */
    protected abstract void breakDown(RuntimeException failure);

    /** Appelée juste avant chaque calcul, une fois les entrées lues : la carte n'est sur aucun autre fil. */
    protected void beforeStep(Board ready) {
    }

    /** Appelée après chaque calcul réussi : la carte n'est sur aucun autre fil. */
    protected void afterStep(Board computed) {
    }

    /** Appelée une fois par seconde tant que la carte fonctionne : le joueur peut arriver après son démarrage. */
    protected void onRunning() {
    }

    /** @return l'alimentation montée sur ce bloc */
    public BoardSupply supply() {
        return BoardSupply.LOGIC_5V;
    }

    /** @return ce que la carte consomme avant d'avoir rien calculé, en watts : les filaments */
    protected double idlePowerW() {
        return 0.0;
    }

    /** La carte a changé d'alimentation : sa résistance vue du réseau est à refaire. */
    protected final void resetLoad() {
        loadOhm = supply().inputOhm(voltageV(), idlePowerW());
        terminalChanged();
    }

    /** @return vrai si l'alimentation donne aux circuits une tension suffisante */
    private boolean powered() {
        return supply().outputV(voltageV()) >= supply().minVccV();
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
        turned |= getBlockState().getValue(BoardHostBlock.FACING) != newState.getValue(BoardHostBlock.FACING);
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
            requestBoard();
        }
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

    /**
     * Met la carte en service, dans l'état sauvegardé s'il y en a un.
     *
     * @param fresh  construit une carte neuve
     * @param resume reprend un état ; {@code IllegalArgumentException} s'il ne convient pas
     */
    protected final void start(Supplier<Board> fresh, Function<BoardState, Board> resume) {
        try {
            board = savedState == null ? fresh.get() : resume(fresh, resume);
        } catch (IllegalArgumentException bug) { // ne doit jamais arrêter le serveur
            breakDown(bug);
        }
        savedState = null;
        ambient = null;
    }

    private Board resume(Supplier<Board> fresh, Function<BoardState, Board> resume) {
        try {
            return resume.apply(BoardStateTag.read(savedState));
        } catch (IllegalArgumentException damaged) {
            SiliciumCraft.LOGGER.warn("État de la carte en {} illisible, elle redémarre : {}",
                    worldPosition.toShortString(), damaged.toString());
            return fresh.get();
        }
    }

    /** Ce que porte le bloc a changé : la carte en service et son état ne valent plus rien. */
    protected final void forgetBoard() {
        board = null;
        savedState = null;
        snapshot = null;
        redstoneChanged = true;
        wakeUpTicks = 0;
        terminalChanged();
    }

    public void readInputs() {
        snapshot = board instanceof LogicBoard ? null : board.save(); // seule carte calculée sur ce fil
        board.setSlowdown(slowdown);
        board.setVcc(supply().outputV(voltageV()));
        if (redstoneChanged) {
            redstoneChanged = false;
            for (BoardFace face : BoardFace.values()) {
                redstoneIn[face.ordinal()] = redstoneFrom(BoardHostBlock.directionOf(getBlockState(), face));
            }
        }
        SignalNetworks signals = BoardManager.get((ServerLevel) level).signals();
        readings++;
        for (BoardFace face : BoardFace.values()) {
            Optional<BusWord> bus = signals.read(this, BoardHostBlock.directionOf(getBlockState(), face));
            BusWord others = bus.orElse(BusWord.NONE);
            busIn[face.ordinal()] = bus.orElse(null);
            board.setBus(face, others);
            board.setRedstone(face, bus.isPresent() ? Board.NO_REDSTONE : redstoneIn[face.ordinal()]);
            conflictsHigh += Integer.bitCount(busOut[face.ordinal()].high() & others.low());
            conflictsLow += Integer.bitCount(busOut[face.ordinal()].low() & others.high());
        }
        senseAmbient();
        beforeStep(board);
    }

    /** Donne aux capteurs ce qui entoure le bloc. Une carte sans capteur ne lit rien. */
    private void senseAmbient() {
        readsLight = board.sensesLight();
        readsTemperature = board.sensesTemperature();
        if (!readsLight && !readsTemperature) {
            return;
        }
        long slot = SensorParts.readingSlot(level.getGameTime(), worldPosition.hashCode(), AMBIENT_PERIOD_TICKS);
        if (ambient == null || slot != ambientSlot) {
            ambientSlot = slot;
            ambient = new Ambient(readsLight ? AmbientReader.lux(level, worldPosition) : UNREAD_LX,
                    readsTemperature ? AmbientReader.celsius(level, worldPosition) : UNREAD_C);
        }
        board.setAmbient(ambient);
    }

    /** @return la lumière mesurée, en lux ; vide si aucun capteur de la carte ne la lit */
    public Optional<Double> sensedLux() {
        return board != null && ambient != null && readsLight ? Optional.of(ambient.lux()) : Optional.empty();
    }

    /** @return la température mesurée, en °C ; vide si aucun capteur de la carte ne la lit */
    public Optional<Double> sensedCelsius() {
        return board != null && ambient != null && readsTemperature ? Optional.of(ambient.celsius())
                : Optional.empty();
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
        afterStep(board);
        setLit(powered());
        long period = level.getGameTime() / POWER_PERIOD_TICKS;
        if (period != powerPeriod) {
            powerPeriod = period;
            updateLoad();
            if (powered()) {
                onRunning();
            }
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
        return turned || getBlockState().getValue(BoardHostBlock.LIT);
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
                BoardHostBlock.notifyRedstone(level, worldPosition, getBlockState(), side);
            }
            return;
        }
        for (BoardFace face : BoardFace.values()) {
            if (outputs[face.ordinal()] != redstoneOut[face.ordinal()] && !isRemoved()) {
                redstoneOut[face.ordinal()] = outputs[face.ordinal()];
                markChunkUnsaved();
                BoardHostBlock.notifyRedstone(level, worldPosition, getBlockState(),
                        BoardHostBlock.directionOf(getBlockState(), face));
            }
        }
    }

    private void setLit(boolean lit) {
        if (getBlockState().getValue(BoardHostBlock.LIT) != lit) {
            // UPDATE_KNOWN_SHAPE : ne consulte pas les voisins, donc ne charge aucun chunk.
            level.setBlock(worldPosition, getBlockState().setValue(BoardHostBlock.LIT, lit),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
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
        double ohm = supply().inputOhm(voltageV(), powerW);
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

    /** @return ce que la carte pilote sur cette face, à la fin de son dernier calcul */
    public BusWord busOut(BoardFace face) {
        return busOut[face.ordinal()];
    }

    @Override
    public boolean hasPins(Direction side) {
        return BoardHostBlock.faceAt(getBlockState(), side).isPresent();
    }

    @Override
    public BusWord signalOut(Direction side) {
        return BoardHostBlock.faceAt(getBlockState(), side).map(this::busOut).orElse(BusWord.NONE);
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

    /** Prend effet au prochain calcul : la carte peut être en vol sur un autre fil. */
    public void setSlowdown(long factor) {
        slowdown = Math.clamp(factor, 1, Board.MAX_SLOWDOWN);
        markChunkUnsaved();
    }

    // ---- Sauvegarde -------------------------------------------------------------------------

    /** L'état de marche n'a pas de sens sur un item. */
    @Override
    @SuppressWarnings("deprecation") // dépréciée pour l'appel, pas pour la redéfinition
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        RUNNING_KEYS.forEach(tag::remove);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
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
        savedState = tag.contains(STATE_KEY) ? tag.getCompound(STATE_KEY) : null;
        wakeUpTicks = savedState == null ? 0 : WAKE_UP_TICKS;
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
        loadOhm = ohm > 0.0 && Double.isFinite(ohm) ? ohm : supply().inputOhm(0.0, idlePowerW());
        slowdown = Math.clamp(tag.getLong(SLOWDOWN_KEY), 1, Board.MAX_SLOWDOWN);
        super.loadAdditional(tag, registries); // signale au réseau la nouvelle charge
    }
}
