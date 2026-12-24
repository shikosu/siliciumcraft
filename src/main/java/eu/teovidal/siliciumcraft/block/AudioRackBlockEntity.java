package eu.teovidal.siliciumcraft.block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.RackCodecs;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.network.RackEditPayload;
import eu.teovidal.siliciumcraft.network.RackSettingsPayload;
import eu.teovidal.siliciumcraft.progression.AudioInvention;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackModule;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSync;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Contenu d'un rack posé : ses modules (des items), ses réglages, ses haut-parleurs.
 *
 * <p>Le serveur fait autorité. Le client en a une copie, mise à jour par les données du bloc (tout) ou par un
 * {@link RackEditPayload} (un geste). Vu du réseau d'énergie, le rack est la résistance de son convertisseur ±12 V.
 */
public class AudioRackBlockEntity extends GridDeviceBlockEntity implements AudioRackView, Clearable {

    /** Haut-parleurs reliés à un rack, au plus. */
    public static final int MAX_SPEAKERS = 4;
    /** Marge au-delà de la portée du joueur, en blocs : celle des coffres et fours vanilla. */
    private static final double REACH_MARGIN = 4.0;
    /** Écart de résistance en dessous duquel le réseau n'est pas recalculé (sans unité). */
    private static final double LOAD_TOLERANCE = 0.02;
    /** Cadence du ménage des haut-parleurs disparus, en ticks. */
    private static final int SPEAKER_CHECK_TICKS = 20;

    private static final String SETTINGS_KEY = "settings";
    private static final String SPEAKERS_KEY = "speakers";
    private static final String PLAYING_KEY = "playing";

    private final NonNullList<ItemStack> modules = NonNullList.withSize(RackSettings.SLOTS, ItemStack.EMPTY);
    private final List<BlockPos> speakers = new ArrayList<>();
    /** Portes tenues : emplacement → joueur qui appuie. Jamais enregistré. */
    private final Map<Integer, ServerPlayer> heldGates = new HashMap<>();
    private final RackSync.Server<UUID> toPlayers = new RackSync.Server<>();
    /** Chez un joueur seulement : ses gestes en route. */
    private final RackSync.Player toServer = new RackSync.Player();
    private RackState state = RackState.empty();
    private boolean playing;
    private double loadOhm = BoardSupply.AUDIO_12V.inputOhm(0.0, 0.0);

    public AudioRackBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.AUDIO_RACK.get(), pos, blockState);
    }

    /** @return vrai si ce joueur peut agir sur le bloc : vivant, présent, à portée */
    public static boolean mayUse(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return !player.isRemoved() && player.isAlive() && !player.isSpectator() && player.level() == level
                && player.canInteractWithBlock(pos, REACH_MARGIN);
    }

    // ---- Vue ------------------------------------------------------------------------------------------

    @Override
    public RackState state() {
        return state;
    }

    @Override
    public boolean isPlaying() {
        return playing;
    }

    @Override
    public List<BlockPos> speakers() {
        return List.copyOf(speakers);
    }

    @Override
    public void apply(RackEdit edit) {
        state.edit(edit).ifPresent(edited -> state = edited);
    }

    // ---- Chez un joueur -------------------------------------------------------------------------------

    /** @return le paquet qui demande au serveur un geste déjà appliqué ici */
    public RackEditPayload request(RackEdit edit) {
        return new RackEditPayload(worldPosition, edit, toServer.next());
    }

    /** Le serveur envoie les réglages qui font foi ; {@code heard} est le dernier geste qu'il a reçu de nous. */
    public void settle(RackSettings settings, int heard) {
        if (toServer.accepts(heard)) {
            RackState settled = new RackState(state.modules(), settings);
            // Le même objet s'il n'y a rien à changer : la façade et le son comparent avec ==.
            if (!settled.settings().equals(state.settings())) {
                state = settled;
            }
        }
    }

    // ---- Modules --------------------------------------------------------------------------------------

    /** @return les piles des 8 emplacements ; à ne pas modifier */
    public NonNullList<ItemStack> modules() {
        return modules;
    }

    public ItemStack module(int slot) {
        return modules.get(slot);
    }

    /** Pose un module lisible dans un emplacement libre. */
    public void insert(int slot, ItemStack stack) {
        modules.set(slot, stack);
        modulesChanged(slot);
    }

    /** @return le module retiré */
    public ItemStack extract(int slot) {
        ItemStack removed = modules.set(slot, ItemStack.EMPTY);
        modulesChanged(slot);
        return removed;
    }

    /** {@code /clone} et {@code /setblock} vident un bloc avant de le remplacer, sinon son contenu tomberait en double. */
    @Override
    public void clearContent() {
        modules.clear();
        state = RackState.empty();
        heldGates.clear();
        setChanged();
        // Un /setblock ou un /fill du même bloc ne le remplace pas : ce rack reste, vidé.
        if (level instanceof ServerLevel) {
            updateLoad();
            sync();
        }
    }

    private static Optional<RackModule> read(ItemStack stack) {
        AudioInvention invention = stack.get(ModDataComponents.AUDIO_INVENTION);
        return Optional.ofNullable(invention).map(found -> new RackModule(found.module(), found.design()));
    }

    private void modulesChanged(int slot) {
        state = state.withModule(slot, read(modules.get(slot)));
        heldGates.remove(slot);
        setChanged();
        if (level instanceof ServerLevel) {
            updatePlaying();
            updateLoad();
            sync();
        }
    }

    // ---- Haut-parleurs --------------------------------------------------------------------------------

    public void addSpeaker(BlockPos speaker) {
        if (!speakers.contains(speaker) && speakers.size() < MAX_SPEAKERS) {
            speakers.add(speaker.immutable());
            setChanged();
            sync();
        }
    }

    public void removeSpeaker(BlockPos speaker) {
        if (speakers.remove(speaker)) {
            setChanged();
            sync();
        }
    }

    /** Oublie les haut-parleurs absents d'un tronçon chargé ; ne charge jamais un tronçon. */
    public void pruneSpeakers() {
        List<BlockPos> gone = speakers.stream().filter(pos -> level.isLoaded(pos)
                && !(level.getBlockEntity(pos) instanceof AudioSpeakerBlockEntity speaker
                        && worldPosition.equals(speaker.rack()))).toList();
        gone.forEach(this::removeSpeaker);
    }

    // ---- Gestes ---------------------------------------------------------------------------------------

    /**
     * Applique un geste demandé par un joueur déjà vérifié.
     *
     * @return faux si le geste est impossible, ou s'il ne change rien
     */
    public boolean edit(ServerPlayer player, RackEdit edit) {
        Optional<RackState> edited = state.edit(edit);
        if (edited.isEmpty() || edited.get().settings().equals(state.settings())) {
            return false;
        }
        state = edited.get();
        if (edit instanceof RackEdit.SetLevel set && set.input() == JackSignal.GATE) {
            heldGates.put(set.slot(), player);
        }
        // Un cordon, un relâchement : la porte n'est plus tenue.
        heldGates.keySet().removeIf(slot -> state.settings().levelV(slot, JackSignal.GATE) == 0.0);
        setChanged();
        return true;
    }

    /** Un geste est arrivé, accepté ou non : tous recevront bientôt les réglages qui font foi. */
    public void heard(ServerPlayer player, int number) {
        toPlayers.heard(player.getUUID(), number, level.getGameTime());
    }

    /** Annonce le geste à tous ceux qui voient le rack, sauf à son auteur, qui l'a déjà appliqué. */
    public void broadcast(RackEdit edit, @Nullable ServerPlayer author) {
        RackEditPayload payload = new RackEditPayload(worldPosition, edit, RackEditPayload.FROM_SERVER);
        watchers().stream().filter(player -> player != author)
                .forEach(player -> PacketDistributor.sendToPlayer(player, payload));
    }

    private List<ServerPlayer> watchers() {
        return ((ServerLevel) level).getChunkSource().chunkMap.getPlayers(new ChunkPos(worldPosition), false);
    }

    void serverTick() {
        ServerLevel serverLevel = (ServerLevel) level;
        releaseGates(serverLevel);
        if (serverLevel.getGameTime() % SPEAKER_CHECK_TICKS == 0) {
            pruneSpeakers();
        }
        if (toPlayers.isDue(serverLevel.getGameTime())) {
            for (ServerPlayer player : watchers()) {
                PacketDistributor.sendToPlayer(player, new RackSettingsPayload(worldPosition, state.settings(),
                        toPlayers.lastHeard(player.getUUID())));
            }
            toPlayers.sent();
        }
    }

    /** Relâche les portes que personne ne tient : le joueur est parti, mort, ailleurs ou trop loin. */
    private void releaseGates(ServerLevel serverLevel) {
        for (RackSettings.Level gate : state.settings().levels()) {
            ServerPlayer holder = heldGates.get(gate.slot());
            if (gate.input() == JackSignal.GATE && gate.volts() != 0.0
                    && (holder == null || !mayUse(holder, serverLevel, worldPosition))) {
                heldGates.remove(gate.slot());
                RackEdit release = new RackEdit.SetLevel(gate.slot(), JackSignal.GATE, 0.0);
                apply(release);
                broadcast(release, null);
                toPlayers.changed(serverLevel.getGameTime());
            }
        }
    }

    // ---- Énergie --------------------------------------------------------------------------------------

    @Override
    public GridTerminal terminal() {
        return new GridTerminal.Load(loadOhm);
    }

    @Override
    protected void onGridSolved(double voltageV, double currentA) {
        super.onGridSolved(voltageV, currentA);
        // isLoaded : pendant le déchargement d'un grand réseau, ce chunk peut déjà être sorti.
        if (!isRemoved() && level.isLoaded(worldPosition)) {
            if (updatePlaying()) {
                sync();
            }
            updateLoad();
        }
    }

    /**
     * Le rack joue si le convertisseur donne sa pleine tension et si les modules tiennent sous la limite des rails.
     *
     * @return vrai si cela vient de changer
     */
    private boolean updatePlaying() {
        boolean now = BoardSupply.AUDIO_12V.outputV(voltageV()) >= BoardSupply.AUDIO_12V.nominalV()
                && !state.isOverloaded();
        boolean changed = now != playing;
        playing = now;
        BlockState blockState = getBlockState();
        if (blockState.getValue(AudioRackBlock.LIT) != now) {
            level.setBlock(worldPosition, blockState.setValue(AudioRackBlock.LIT, now),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        return changed;
    }

    /**
     * Résistance du convertisseur vue du réseau. En surcharge, il ne donne pas plus que ses rails. Sous 9 V, ses rails
     * baissent, et la puissance des modules avec le carré de leur tension : une charge à puissance constante tirerait au
     * contraire de plus en plus de courant, et ferait s'écrouler le réseau en boucle.
     */
    private double loadOhm(double voltageV) {
        double railShare = BoardSupply.AUDIO_12V.outputV(voltageV) / BoardSupply.AUDIO_12V.nominalV();
        return BoardSupply.AUDIO_12V.inputOhm(voltageV,
                railShare * railShare * Math.min(state.powerW(), RackState.MAX_POWER_W));
    }

    private void updateLoad() {
        double ohm = loadOhm(voltageV());
        if (Math.abs(ohm / loadOhm - 1.0) > LOAD_TOLERANCE) {
            loadOhm = ohm;
            terminalChanged();
        }
    }

    // ---- Sauvegarde et synchronisation ----------------------------------------------------------------

    /** Le disque ne garde pas les portes : personne ne les tiendrait au rechargement. */
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, modules, registries);
        RackSettings settings = state.settings();
        putSettings(tag, new RackSettings(settings.cables(), settings.levels().stream()
                .filter(level -> level.input() != JackSignal.GATE).toList(), settings.pots(), settings.outputSlot(),
                settings.volume()), registries);
        tag.putLongArray(SPEAKERS_KEY, speakers.stream().mapToLong(BlockPos::asLong).toArray());
    }

    private void putSettings(CompoundTag tag, RackSettings settings, HolderLookup.Provider registries) {
        RackCodecs.SETTINGS.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), settings)
                .resultOrPartial(error -> SiliciumCraft.LOGGER.error("Rack {} : réglages non écrits : {}",
                        worldPosition, error))
                .ifPresent(encoded -> tag.put(SETTINGS_KEY, encoded));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        modules.clear();
        // Un item illisible donne un emplacement vide ; le jeu le note dans le journal.
        ContainerHelper.loadAllItems(tag, modules, registries);
        for (int slot = 0; slot < modules.size(); slot++) {
            ItemStack stack = modules.get(slot);
            if (!stack.isEmpty() && !(stack.is(ModItems.RACK_MODULE) && read(stack).isPresent())) {
                SiliciumCraft.LOGGER.warn("Rack {} : l'emplacement {} contenait {}, qui n'est pas un module",
                        worldPosition, slot, stack);
                modules.set(slot, ItemStack.EMPTY);
            }
        }
        RackSettings settings = !tag.contains(SETTINGS_KEY) ? RackSettings.EMPTY
                : RackCodecs.SETTINGS.parse(registries.createSerializationContext(NbtOps.INSTANCE),
                                tag.get(SETTINGS_KEY))
                        .resultOrPartial(error -> SiliciumCraft.LOGGER.warn("Rack {} : réglages illisibles : {}",
                                worldPosition, error))
                        .orElse(RackSettings.EMPTY);
        // Chez un joueur dont un geste est en route, ces réglages sont périmés ; settle donnera les bons.
        state = new RackState(modules.stream().map(AudioRackBlockEntity::read).toList(),
                toServer.isWaiting() ? state.settings() : settings);
        speakers.clear();
        for (long speaker : tag.getLongArray(SPEAKERS_KEY)) {
            if (speakers.size() < MAX_SPEAKERS) {
                speakers.add(BlockPos.of(speaker));
            }
        }
        heldGates.clear();
        playing = tag.getBoolean(PLAYING_KEY);
        loadOhm = loadOhm(0.0);
        super.loadAdditional(tag, registries); // signale au réseau la nouvelle charge
    }

    /** Tout ce que la façade, le rendu et le son lisent, portes comprises. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveCustomOnly(registries);
        putSettings(tag, state.settings(), registries);
        tag.putBoolean(PLAYING_KEY, playing);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private void sync() {
        if (level instanceof ServerLevel && level.isLoaded(worldPosition)) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }
}
