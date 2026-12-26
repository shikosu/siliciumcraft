package eu.teovidal.siliciumcraft.client.screen;

import java.util.Optional;
import java.util.function.BiConsumer;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import eu.teovidal.siliciumcraft.client.sound.PcmSound;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.sim.audio.ListenedSignal;
import eu.teovidal.siliciumcraft.sim.audio.ListeningResult;
import eu.teovidal.siliciumcraft.sim.audio.ListeningResult.Ending;
import eu.teovidal.siliciumcraft.sim.audio.ListeningSession;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ExtractedCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;

/**
 * Bouton « Écouter » de l'éditeur électronique : lance le calcul, montre son avancement, joue le son et dit ce qui
 * s'est mal passé.
 *
 * <pre>
 *   repos ──clic──► calcul ──fini──► lecture ──fin du son──► repos
 *                     └──clic──► repos  ◄──clic──┘
 * </pre>
 */
final class ListenControl {

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Retard maximal de la fin d'un son sur sa durée. Si le joueur met le volume à zéro en route, le moteur de son
     * du jeu oublie de retirer ce son de ses sons actifs : sans cette limite, le bouton resterait sur « Arrêter ».
     */
    private static final long END_MARGIN_MS = 1_000;
    /** Marge du texte d'un bouton, des deux côtés ensemble, en pixels d'interface. */
    private static final int BUTTON_MARGINS = 8;

    private final BiConsumer<Component, Integer> say;
    /** Créée au premier clic ; {@code null} avant, et une fois l'écran fermé. */
    private ListeningSession session;
    /** Son en cours de lecture, ou {@code null}. */
    private PcmSound playing;
    private long playingUntilMs;

    /** @param say affiche un message dans la barre d'état, avec sa couleur */
    ListenControl(BiConsumer<Component, Integer> say) {
        this.say = say;
    }

    private boolean isComputing() {
        return session != null && session.isRunning();
    }

    /** @return vrai pendant un calcul ou une lecture : le prochain clic l'arrête */
    boolean isBusy() {
        return isComputing() || playing != null;
    }

    /**
     * Lance l'écoute d'un schéma sans erreur. Le circuit est extrait une fois pour toutes : le joueur peut continuer
     * à dessiner.
     *
     * @param probe voie choisie à l'oscilloscope, s'il y en a une
     */
    void start(SchematicDesign design, Optional<GridPoint> probe) {
        Options options = Minecraft.getInstance().options;
        if (options.getSoundSourceVolume(SoundSource.MASTER) <= 0.0F
                || options.getSoundSourceVolume(SoundSource.RECORDS) <= 0.0F) {
            // Le jeu ne jouerait rien, sans le dire : autant ne pas faire attendre le calcul.
            say(Component.translatable("screen.siliciumcraft.editor.listen.muted"), SheetEditorScreen.WARNING);
            return;
        }
        ExtractedCircuit circuit = CircuitExtractor.forPreview(design);
        Optional<ListenedSignal> signal = ListenedSignal.choose(circuit, probe);
        if (signal.isEmpty()) {
            say(Component.translatable("screen.siliciumcraft.editor.listen.nothing"), SheetEditorScreen.WARNING);
            return;
        }
        if (session == null) {
            session = new ListeningSession();
        }
        session.start(circuit, signal.get());
    }

    /** Arrête le calcul et le son. */
    void stop() {
        if (session != null) {
            session.cancel();
        }
        if (playing != null) {
            Minecraft.getInstance().getSoundManager().stop(playing);
            playing = null;
        }
    }

    /** L'écran se ferme. */
    void close() {
        stop();
        if (session != null) {
            session.close();
            session = null;
        }
    }

    /** Vingt fois par seconde : joue le son dès qu'il est prêt, et remarque sa fin. */
    void tick() {
        if (playing != null && (Util.getMillis() > playingUntilMs
                || !Minecraft.getInstance().getSoundManager().isActive(playing))) {
            playing = null;
        }
        if (session == null) {
            return;
        }
        try {
            session.poll().ifPresent(this::finish);
        } catch (IllegalStateException bug) {
            // Une erreur du mod ne doit pas fermer le jeu : le joueur perdrait son schéma.
            LOGGER.error("Écoute d'un schéma interrompue", bug);
            say(InventionReportScreen.issueText(new ErcIssue(ErcIssue.Code.NUMERICAL, new GridPoint(0, 0), "")),
                    SheetEditorScreen.ERROR);
        }
    }

    private void finish(ListeningResult result) {
        if (!result.isSilent()) {
            playing = new PcmSound(result.samples(), ListeningResult.RATE_HZ);
            playingUntilMs = Util.getMillis() + Math.round(1.0e3 * result.durationS()) + END_MARGIN_MS;
            Minecraft.getInstance().getSoundManager().play(playing);
        }
        switch (result.ending()) {
            case Ending.Burnt burnt -> say(Component.translatable("screen.siliciumcraft.editor.listen.burnt",
                    burnt.part().ref()), SheetEditorScreen.ERROR);
            case Ending.Failed failed -> say(InventionReportScreen.issueText(failed.issue()),
                    SheetEditorScreen.ERROR);
            case Ending.TooSlow slow -> say(Component.translatable("screen.siliciumcraft.editor.listen.slow",
                    format(result.durationS(), "s")), SheetEditorScreen.WARNING);
            case Ending.Complete complete -> {
                if (result.isSilent()) {
                    say(Component.translatable("screen.siliciumcraft.editor.listen.silent"),
                            SheetEditorScreen.WARNING);
                } else if (result.isLoud()) {
                    say(Component.translatable("screen.siliciumcraft.editor.listen.loud",
                            format(result.peak(), result.unit())), SheetEditorScreen.WARNING);
                }
            }
        }
    }

    private static String format(double value, String unit) {
        return EngineeringFormat.format(value, unit, InventionReportScreen.locale());
    }

    private void say(Component text, int color) {
        say.accept(text, color);
    }

    // ---- Texte du bouton ---------------------------------------------------------------

    /**
     * @param withProgress vrai pour que la phrase d'avancement tienne aussi ; sinon elle se réduit à « 42 % »
     * @return la largeur d'un bouton où « Écouter » et « Arrêter » tiennent, en pixels d'interface
     */
    static int buttonWidth(Font font, boolean withProgress) {
        int text = Math.max(font.width(idleText()), font.width(stopText()));
        return BUTTON_MARGINS + (withProgress ? Math.max(text, font.width(progressText(99))) : text);
    }

    /** @return le texte le plus long qui tient dans un bouton de cette largeur, sans défiler */
    Component label(Font font, int buttonWidth) {
        int room = buttonWidth - BUTTON_MARGINS / 2;
        if (isComputing()) {
            int percent = Math.min(99, (int) (100.0 * session.progress()));
            return longest(font, room, progressText(percent), Component.literal(percent + " %"),
                    Component.literal(Integer.toString(percent)));
        }
        return playing != null ? longest(font, room, stopText(), Component.literal("■"))
                : longest(font, room, idleText(), Component.literal("♪"));
    }

    /** @param texts du plus long au plus court */
    private static Component longest(Font font, int room, Component... texts) {
        for (Component text : texts) {
            if (font.width(text) <= room) {
                return text;
            }
        }
        return texts[texts.length - 1];
    }

    private static Component idleText() {
        return Component.translatable("screen.siliciumcraft.editor.listen");
    }

    private static Component stopText() {
        return Component.translatable("screen.siliciumcraft.editor.listen.stop");
    }

    private static Component progressText(int percent) {
        return Component.translatable("screen.siliciumcraft.editor.listen.progress", percent);
    }
}
