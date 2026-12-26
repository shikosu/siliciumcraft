package eu.teovidal.siliciumcraft.gametest;

import com.google.gson.JsonObject;
import eu.teovidal.siliciumcraft.block.ChassisBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.TerminalBlockEntity;
import eu.teovidal.siliciumcraft.design.BlobStore;
import eu.teovidal.siliciumcraft.design.CardStacks;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Assembler;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ExampleProgram;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import eu.teovidal.siliciumcraft.sim.cpu.TerminalBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/** Machines absentes des grandes usines : fil, bobines, rubans, diffusion, vide, lithographie fine, graveur de ROM. */
final class MontagesMachines implements FamilleDeMontages {

    private static final UUID AUTEUR = new UUID(0, 1);
    /** Classe ISO de la salle blanche d'où sortent les wafers déjà finis des testeurs. */
    private static final int ISO_DE_LA_LIGNE = 5;
    /** Positions en z des testeurs de la lithographie, dans l'ordre T1, T2, T3. */
    private static final int[] Z_DES_TESTEURS = {8, 4, 0};
    /** Ce que la vérification tape au terminal : le programme doit le renvoyer. */
    private static final String FRAPPE = "essai42";

    @Override
    public String nom() {
        return "machines";
    }

    @Override
    public String titre() {
        return "fil, transistors et tubes, lithographie fine, ROM";
    }

    @Override
    public Optional<ItemStack> objet(String nom) {
        return Optional.ofNullable(switch (nom) {
            case "plan_ram" -> planRam();
            case "wafer_fini:T1" -> waferFini(Lithography.T1);
            case "wafer_fini:T2" -> waferFini(Lithography.T2);
            case "wafer_fini:T3" -> waferFini(Lithography.T3);
            case "rom_vierge" -> carte(ModItems.ROM_CARD.toStack(), MacroSpec.memory(MacroKind.ROM), 4);
            default -> null;
        });
    }

    private static ItemStack planRam() {
        ItemStack plan = ModItems.MACRO_PLAN.toStack();
        plan.set(ModDataComponents.MACRO, MacroSpec.memory(MacroKind.RAM));
        return plan;
    }

    /** Un wafer de puces RAM qui a reçu toutes ses couches, en salle blanche, à cette finesse. */
    private static ItemStack waferFini(Lithography tier) {
        MacroSpec ram = MacroSpec.memory(MacroKind.RAM);
        int steps = tier.steps().size();
        int defects = ChipYield.NEW_WAFER_DEFECTS + 2 * steps * ChipYield.addedDefects(tier, ISO_DE_LA_LIGNE);
        ItemStack wafer = ModItems.WAFER.toStack();
        wafer.set(ModDataComponents.WAFER, new WaferState(
                Optional.of(new MaskSet(new DesignRef(ram.kind().name(), ram.fingerprint()), tier)), steps, false,
                defects));
        return wafer;
    }

    private static ItemStack carte(ItemStack vierge, MacroSpec puce, int nombre) {
        return CardStacks.mount(vierge, Collections.nCopies(nombre, ComputerTestKit.chip(puce)));
    }

    @Override
    public void regler(ServerLevel level, BlockPos at, JsonObject block) {
        if (block.has("bande")) {
            MachineBlockEntity graveur = (MachineBlockEntity) level.getBlockEntity(at);
            graveur.items().setStackInSlot(1, bande(level, block.get("bande").getAsString()));
        }
        if (block.has("cartes")) {
            ChassisBlockEntity chassis = (ChassisBlockEntity) level.getBlockEntity(at);
            // La quatrième case, la ROM, reste vide : c'est le bras qui l'apporte.
            List<ItemStack> cards = Arrays.asList(ModItems.POWER_CARD.toStack(),
                    carte(ModItems.CPU_CARD.toStack(), ComputerTestKit.CPU, 1),
                    carte(ModItems.RAM_CARD.toStack(), MacroSpec.memory(MacroKind.RAM), 4), ItemStack.EMPTY,
                    ModItems.IO_CARD.toStack());
            for (int slot = 0; slot < cards.size(); slot++) {
                chassis.items().setStackInSlot(slot, cards.get(slot));
            }
            chassis.setChanged();
        }
    }

    /** La bande programme telle que le terminal l'écrit : assemblée, rangée sur le serveur. */
    private static ItemStack bande(ServerLevel level, String file) {
        String source = Arrays.stream(ExampleProgram.values()).filter(e -> e.fileName().equals(file)).findFirst()
                .orElseThrow().source();
        ItemStack tape = ModItems.PROGRAM_TAPE.toStack();
        tape.set(ModDataComponents.PROGRAM, BlobStore.get(level.getServer())
                .put(AUTEUR, Assembler.assemble(source).image(), file).orElseThrow());
        return tape;
    }

    /** Au poste de programmation, une fois la phrase affichée : taper au terminal. Le bras, lui, est lancé par le plan. */
    @Override
    public void jouer(ServerLevel level, String plan, BlockPos origine, int tick) {
        if (plan.equals("programmation") && tick % 40 == 0 && affiche(level, origine, "something :")
                && !affiche(level, origine, FRAPPE)
                && level.getBlockEntity(origine.offset(2, 1, 0)) instanceof ChassisBlockEntity chassis) {
            // La méthode serveur qu'appelle le paquet de l'écran du terminal.
            chassis.type(FRAPPE.getBytes(StandardCharsets.US_ASCII));
        }
    }

    private static boolean affiche(ServerLevel level, BlockPos origine, String text) {
        return level.getBlockEntity(origine.offset(3, 1, 0)) instanceof TerminalBlockEntity terminal
                && ecran(terminal).contains(text);
    }

    @Override
    public boolean reussi(ServerLevel level, String plan, BlockPos origine, int tick) {
        return switch (plan) {
            case "fil" -> contient(level, origine.offset(8, 1, 0), stack -> {
                ReelContent reel = stack.get(ModDataComponents.REEL);
                return reel != null && reel.isFull() && reel.item() == ModItems.INDUCTOR.get();
            });
            case "litho_fine" -> litho(level, origine);
            case "programmation" -> affiche(level, origine, "Bonjour") && affiche(level, origine, FRAPPE);
            default -> true;
        };
    }

    private static boolean litho(ServerLevel level, BlockPos origine) {
        boolean ok = masques(level, origine.offset(2, 1, 0), Lithography.T3)
                && masques(level, origine.offset(2, 1, 4), Lithography.T2);
        for (Lithography tier : Lithography.values()) {
            ok &= contient(level, origine.offset(6, 1, Z_DES_TESTEURS[tier.ordinal()]), stack -> {
                SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
                return chip != null && chip.key().tier() == tier;
            });
        }
        return ok;
    }

    private static boolean masques(ServerLevel level, BlockPos at, Lithography tier) {
        return contient(level, at, stack -> {
            MaskSet masks = stack.get(ModDataComponents.MASKS);
            return masks != null && masks.tier() == tier;
        });
    }

    private static boolean contient(ServerLevel level, BlockPos at, Predicate<ItemStack> wanted) {
        if (level.getBlockEntity(at) instanceof Container container) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                if (wanted.test(container.getItem(slot))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String ecran(TerminalBlockEntity terminal) {
        StringBuilder text = new StringBuilder();
        for (int row = 0; row < TerminalBuffer.ROWS; row++) {
            text.append(terminal.screen().line(row).stripTrailing()).append('\n');
        }
        return text.toString();
    }

    /** Contenu des machines et des coffres, pour comprendre un échec. */
    @Override
    public String etat(ServerLevel level, String plan, BlockPos origine) {
        if (!List.of("fil", "composants_actifs", "litho_fine", "programmation").contains(plan)) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        for (BlockPos at : BlockPos.betweenClosed(origine.offset(0, 1, 0), origine.offset(8, 1, 8))) {
            if (level.getBlockEntity(at) instanceof MachineBlockEntity machine) {
                text.append(" [").append(machine.kind().getSerializedName()).append(' ').append(machine.status());
                for (int slot = 0; slot < machine.items().getSlots(); slot++) {
                    ItemStack stack = machine.items().getStackInSlot(slot);
                    if (!stack.isEmpty()) {
                        text.append(' ').append(slot).append(':').append(stack.getCount()).append('×')
                                .append(stack.getItem());
                    }
                }
                text.append(']');
            }
        }
        if (level.getBlockEntity(origine.offset(2, 1, 0)) instanceof ChassisBlockEntity chassis) {
            text.append(" châssis ").append(chassis.status()).append(' ').append(chassis.program());
        }
        return text.toString();
    }
}
