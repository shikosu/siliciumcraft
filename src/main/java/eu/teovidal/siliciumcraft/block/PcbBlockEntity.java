package eu.teovidal.siliciumcraft.block;

import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import com.mojang.serialization.Codec;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.board.BoardCompiler;
import eu.teovidal.siliciumcraft.design.BoardCodecs;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.BurntPart;
import eu.teovidal.siliciumcraft.design.LogicCodecs;
import eu.teovidal.siliciumcraft.design.SchematicCodecs;
import eu.teovidal.siliciumcraft.progression.Milestone;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.board.AnalogBoard;
import eu.teovidal.siliciumcraft.sim.board.Board;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardSound;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.block.state.BlockState;

/**
 * Carte posée : son plan, dont la simulation est tirée.
 *
 * <pre>
 *   item (plan + brochage) ─► design ─► compilation (fil à part) ─► board, qui avance à chaque tick
 * </pre>
 */
public class PcbBlockEntity extends BoardHostBlockEntity {

    private static final String LOGIC_KEY = "logic";
    private static final String SCHEMATIC_KEY = "schematic";
    private static final String PINOUT_KEY = "pinout";
    private static final String BURNT_KEY = "burnt_parts";
    private static final List<String> DESIGN_KEYS = List.of(LOGIC_KEY, SCHEMATIC_KEY, PINOUT_KEY);

    private static final double NO_TUBE = -1.0;
    /** Chauffe à partir de laquelle un tube est chaud (sans unité, de 0 à 1). */
    private static final double HOT = 0.9;
    /** Débits des sons d'une carte, en ticks, et leurs volumes (sans unité). */
    private static final int CLICK_PERIOD_TICKS = 4;
    private static final int BUZZ_PERIOD_TICKS = 10;
    private static final float CLICK_VOLUME = 0.35F;
    private static final float BUZZ_VOLUME = 0.6F;

    @Nullable
    private BoardDesign design;
    private String fingerprint = "";
    /** Raison pour laquelle ce plan ne peut pas fonctionner. */
    @Nullable
    private ErcIssue defect;
    /** Plan que cette version du mod ne sait pas lire : réécrit tel quel, jamais effacé. */
    @Nullable
    private CompoundTag unreadableDesign;
    /** Composants partis en fumée depuis la fabrication de cette carte. */
    private List<BurntPart> burntParts = List.of();
    /** Recopiée après chaque calcul : la carte elle-même peut être sur un autre fil. */
    private double warmth = NO_TUBE;
    private long lastClickTick = -CLICK_PERIOD_TICKS;
    private long lastBuzzTick = -BUZZ_PERIOD_TICKS;
    @Nullable
    private BoardSound lastSound;
    private int soundCount;

    public PcbBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PCB.get(), pos, state);
    }

    // ---- Fonctionnement ---------------------------------------------------------------

    @Override
    public boolean isWorkable() {
        return design != null && defect == null;
    }

    @Override
    protected void requestBoard() {
        BoardCompiler.request(design, fingerprint).ifPresent(outcome -> {
            switch (outcome) {
                case BoardCompiler.Ready ready -> start(() -> ready.board().start(design.pinout()),
                        state -> ready.board().resume(design.pinout(), state));
                case BoardCompiler.Refused refused -> refuse(refused.issue());
            }
        });
    }

    private void refuse(ErcIssue issue) {
        defect = issue;
        terminalChanged(); // elle ne consomme plus rien
    }

    /** Elle s'arrête, avec une explication si on en a une. */
    @Override
    protected void breakDown(RuntimeException failure) {
        if (failure instanceof ErcException explained) {
            refuse(explained.issue());
        } else {
            SiliciumCraft.LOGGER.error("Panne de la carte en {}", worldPosition.toShortString(), failure);
            refuse(new ErcIssue(ErcIssue.Code.BAD_CIRCUIT, new GridPoint(0, 0), ""));
        }
    }

    @Override
    protected void afterStep(Board computed) {
        if (computed instanceof AnalogBoard analog) {
            warmth = analog.warmth().orElse(NO_TUBE);
            play(analog.takeSounds());
        }
        List<Part> burnt = computed.takeBurnt();
        if (!burnt.isEmpty()) {
            removeBurnt(burnt);
        }
    }

    @Override
    protected void onRunning() {
        Milestone.BOARD_RUNNING.reachedAt(level, worldPosition);
        if (warmth >= HOT) {
            Milestone.TUBES_WARM.reachedAt(level, worldPosition);
        }
    }

    @Override
    public BoardSupply supply() {
        return design == null ? BoardSupply.LOGIC_5V : design.supply();
    }

    @Override
    protected double idlePowerW() {
        return design instanceof BoardDesign.Analog analog ? BoardSupply.HEATER_W * analog.design().parts()
                .stream().filter(part -> ComponentCatalog.isTube(part.kind())).count() : 0.0;
    }

    /** Joue les sons de la carte, sans dépasser un clic tous les 4 ticks et un ton tous les 10. */
    private void play(List<BoardSound> sounds) {
        long now = level.getGameTime();
        for (BoardSound sound : sounds) {
            boolean click = sound.kind() == BoardSound.Kind.CLICK;
            if (now - (click ? lastClickTick : lastBuzzTick) < (click ? CLICK_PERIOD_TICKS : BUZZ_PERIOD_TICKS)) {
                continue;
            }
            if (click) {
                lastClickTick = now;
                Milestone.RELAY_CLICKED.reachedAt(level, worldPosition);
            } else {
                lastBuzzTick = now;
            }
            lastSound = sound;
            soundCount++;
            level.playSound(null, worldPosition,
                    click ? SoundEvents.STONE_BUTTON_CLICK_ON : SoundEvents.NOTE_BLOCK_BIT.value(),
                    SoundSource.BLOCKS, click ? CLICK_VOLUME : BUZZ_VOLUME, sound.pitch());
        }
    }

    /** @return la chauffe des tubes au dernier calcul, de 0 à 1 ; négatif s'il n'y en a pas */
    public double warmth() {
        return warmth;
    }

    /** @return le dernier son joué */
    public Optional<BoardSound> lastSound() {
        return Optional.ofNullable(lastSound);
    }

    /** @return le nombre de sons joués depuis la pose */
    public int soundCount() {
        return soundCount;
    }

    /** Un composant grillé part en fumée : il disparaît aussi du plan que porte cette carte. */
    private void removeBurnt(List<Part> burnt) {
        design = design.without(burnt);
        fingerprint = design.fingerprint();
        burntParts = BurntPart.append(burntParts, burnt);
        markChunkUnsaved();
        Milestone.PART_BURNT.reachedAt(level, worldPosition);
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

    // ---- Accès --------------------------------------------------------------------------

    public Optional<BoardDesign> design() {
        return Optional.ofNullable(design);
    }

    public Optional<ErcIssue> defect() {
        return Optional.ofNullable(defect);
    }

    /** @return les composants partis en fumée, du plus ancien au plus récent */
    public List<BurntPart> burntParts() {
        return burntParts;
    }

    private void setDesign(@Nullable BoardDesign newDesign) {
        design = newDesign;
        fingerprint = newDesign == null ? "" : newDesign.fingerprint();
        defect = null;
        unreadableDesign = null;
        warmth = NO_TUBE;
        forgetBoard();
        if (supply() != BoardSupply.LOGIC_5V) {
            resetLoad();
        }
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
        burntParts = input.getOrDefault(ModDataComponents.BURNT_PARTS, List.of());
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
        if (!burntParts.isEmpty()) {
            components.set(ModDataComponents.BURNT_PARTS, burntParts);
        }
    }

    /** Le plan est déjà dans les components. */
    @Override
    @SuppressWarnings("deprecation") // dépréciée pour l'appel, pas pour la redéfinition
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        DESIGN_KEYS.forEach(tag::remove);
        tag.remove(BURNT_KEY);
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
        if (!burntParts.isEmpty()) {
            tag.put(BURNT_KEY, BurntPart.CODEC.encodeStart(ops, burntParts).getOrThrow());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        // L'empreinte est toujours recalculée : lue ici, elle pourrait désigner le plan d'un autre.
        setDesign(BoardStacks.assemble(read(LogicCodecs.CODEC, ops, tag, LOGIC_KEY),
                read(SchematicCodecs.CODEC, ops, tag, SCHEMATIC_KEY),
                read(BoardCodecs.PINOUT, ops, tag, PINOUT_KEY)).orElse(null));
        if (design == null && (tag.contains(LOGIC_KEY) || tag.contains(SCHEMATIC_KEY))) {
            unreadableDesign = new CompoundTag();
            DESIGN_KEYS.stream().filter(tag::contains)
                    .forEach(key -> unreadableDesign.put(key, tag.get(key).copy()));
        }
        List<BurntPart> savedBurnt = read(BurntPart.CODEC, ops, tag, BURNT_KEY);
        burntParts = savedBurnt == null ? List.of() : savedBurnt;
        super.loadAdditional(tag, registries);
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
