package eu.teovidal.siliciumcraft.gametest;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import eu.teovidal.siliciumcraft.block.ChassisBlockEntity;
import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.design.BlobStore;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

/** Outils des GameTests de l'ordinateur : puces, cartes montées à l'établi, programmes écrits à la main. */
final class ComputerTestKit {

    /** Portes du processeur de test : 10 ns, 20 ns, 50 pJ. */
    static final MacroSpec CPU = MacroSpec.cpu(10_000, 20_000, 50_000_000);

    /** Joueur fictif à qui appartiennent les programmes des tests. */
    private static final UUID AUTHOR = new UUID(0, 1);

    private ComputerTestKit() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return une puce telle que la sort le testeur, au tier 1 */
    static ItemStack chip(MacroSpec macro) {
        Lithography tier = Lithography.T1;
        ItemStack chip = ModItems.CHIP.toStack();
        chip.set(ModDataComponents.MACRO, macro);
        chip.set(ModDataComponents.SILICON_CHIP, new SiliconChip(new ChipKey(macro.fingerprint(), tier),
                macro.transistors(tier), macro.pins(tier)));
        return chip;
    }

    /** @return ce que donne la grille 3 × 3 remplie avec ces piles ; vide si aucune recette ne convient */
    static ItemStack craft(GameTestHelper helper, List<ItemStack> grid) {
        List<ItemStack> cells = new ArrayList<>(grid);
        while (cells.size() < 9) {
            cells.add(ItemStack.EMPTY);
        }
        CraftingInput input = CraftingInput.of(3, 3, cells);
        return helper.getLevel().getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(recipe -> recipe.value().assemble(input, helper.getLevel().registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    /** @return la carte et quatre fois cette puce, assemblées par la recette */
    static ItemStack memoryCard(GameTestHelper helper, ItemStack blank, MacroKind kind) {
        ItemStack chip = chip(MacroSpec.memory(kind));
        ItemStack card = craft(helper, List.of(blank, chip.copy(), chip.copy(), chip.copy(), chip.copy()));
        helper.assertTrue(!card.isEmpty(), "carte " + kind + " non assemblée");
        return card;
    }

    static ItemStack cpuCard(GameTestHelper helper) {
        ItemStack card = craft(helper, List.of(ModItems.CPU_CARD.toStack(), chip(CPU)));
        helper.assertTrue(!card.isEmpty(), "carte processeur non assemblée");
        return card;
    }

    static BlobRef store(GameTestHelper helper, byte[] program, String name) {
        return BlobStore.get(helper.getLevel().getServer()).put(AUTHOR, program, name).orElseThrow();
    }

    /** Pose un châssis dont la face droite regarde vers le nord, sans cartes. */
    static ChassisBlockEntity place(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, GridTestKit.machine(ModBlocks.CHASSIS.get(), Direction.EAST));
        return helper.getBlockEntity(pos);
    }

    /** Met alimentation, processeur, RAM, ROM gravée avec ce programme et carte d'entrées-sorties. */
    static void fill(GameTestHelper helper, ChassisBlockEntity chassis, int... program) {
        ItemStack rom = memoryCard(helper, ModItems.ROM_CARD.toStack(), MacroKind.ROM);
        rom.set(ModDataComponents.PROGRAM, store(helper, bytes(program), "test"));
        List<ItemStack> cards = List.of(ModItems.POWER_CARD.toStack(), cpuCard(helper),
                memoryCard(helper, ModItems.RAM_CARD.toStack(), MacroKind.RAM), rom, ModItems.IO_CARD.toStack());
        for (int slot = 0; slot < cards.size(); slot++) {
            chassis.items().setStackInSlot(slot, cards.get(slot));
        }
    }

    // ---- Un assembleur de poche (le vrai est celui du terminal) -------------------------

    static byte[] bytes(int... words) {
        ByteBuffer buffer = ByteBuffer.allocate(4 * words.length).order(ByteOrder.LITTLE_ENDIAN);
        buffer.asIntBuffer().put(words);
        return buffer.array();
    }

    static int lui(int rd, int address) {
        return address & 0xFFFF_F000 | rd << 7 | Rv32Encoding.LUI;
    }

    static int addi(int rd, int rs1, int immediate) {
        return immediate << 20 | rs1 << 15 | rd << 7 | Rv32Encoding.OP_IMM;
    }

    static int lw(int rd, int offset, int rs1) {
        return offset << 20 | rs1 << 15 | 2 << 12 | rd << 7 | Rv32Encoding.LOAD;
    }

    static int sw(int rs2, int offset, int rs1) {
        return offset >> 5 << 25 | rs2 << 20 | rs1 << 15 | 2 << 12 | (offset & 31) << 7 | Rv32Encoding.STORE;
    }

    /** BEQ x0, x0 : saut inconditionnel de ce nombre d'instructions, négatif vers l'arrière. */
    static int loop(int words) {
        int offset = 4 * words;
        return (offset >> 12 & 1) << 31 | (offset >> 5 & 0x3F) << 25 | (offset >> 1 & 15) << 8
                | (offset >> 11 & 1) << 7 | Rv32Encoding.BRANCH;
    }
}
